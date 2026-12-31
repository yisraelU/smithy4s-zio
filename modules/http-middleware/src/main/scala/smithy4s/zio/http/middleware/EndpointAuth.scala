package smithy4s.zio.http.middleware

import smithy4s.zio.http.middleware.internal.{
  ClientMiddleware,
  ServerMiddleware
}
import smithy4s.zio.http.{
  ClientEndpointMiddleware,
  EnvironmentServerEndpointMiddleware
}
import zio.http.{Header, Headers, Request, Response, Status}
import zio.{FiberRef, RIO, Task, UIO, Unsafe, ZIO}

import java.nio.charset.StandardCharsets.UTF_8
import java.util.Base64
import scala.util.Try
import scala.util.control.NoStackTrace

object EndpointAuth {

  final case class InvalidCredentials(reason: String)
      extends RuntimeException(reason)
      with NoStackTrace

  def server[R](
      authenticate: Credentials => RIO[R, Any]
  ): EnvironmentServerEndpointMiddleware[R] =
    serverMiddleware[R, Any](authenticate, None, (_, run) => run)

  def server[R](
      authenticate: Credentials => RIO[R, Any],
      missing: => Throwable
  ): EnvironmentServerEndpointMiddleware[R] =
    serverMiddleware[R, Any](authenticate, Some(() => missing), (_, run) => run)

  def principal[A]: Principal[A] =
    new Principal[A](
      Unsafe.unsafe { implicit unsafe =>
        FiberRef.unsafe.make[Option[A]](None)
      }
    )

  final class Principal[A] private[EndpointAuth] (ref: FiberRef[Option[A]]) {

    def get: UIO[Option[A]] = ref.get

    def server[R](
        authenticate: Credentials => RIO[R, A]
    ): EnvironmentServerEndpointMiddleware[R] =
      serverMiddleware[R, A](authenticate, None, provide)

    def server[R](
        authenticate: Credentials => RIO[R, A],
        missing: => Throwable
    ): EnvironmentServerEndpointMiddleware[R] =
      serverMiddleware[R, A](authenticate, Some(() => missing), provide)

    private def provide[R](
        principal: A,
        run: ZIO[R, Throwable, Response]
    ): ZIO[R, Throwable, Response] =
      ref.locally(Some(principal))(run)
  }

  def client(credentials: Credentials): ClientEndpointMiddleware =
    client(ZIO.succeed(credentials))

  def client(credentials: Task[Credentials]): ClientEndpointMiddleware =
    ClientMiddleware { info =>
      val schemes = AuthScheme.requirement(info).schemes
      run =>
        if (schemes.isEmpty) run
        else
          outgoing =>
            credentials.flatMap { current =>
              run(attach(current, schemes, outgoing))
            }
    }

  private def serverMiddleware[R, A](
      authenticate: Credentials => RIO[R, A],
      missing: Option[() => Throwable],
      provide: (A, ZIO[R, Throwable, Response]) => ZIO[R, Throwable, Response]
  ): EnvironmentServerEndpointMiddleware[R] =
    ServerMiddleware[R] { (info, _) =>
      val requirement = AuthScheme.requirement(info)
      val unauthorized = challenge(requirement.schemes)
      run =>
        if (requirement.schemes.isEmpty) run
        else
          request =>
            extract(requirement.schemes, request) match {
              case Some(credentials) =>
                authenticate(credentials)
                  .foldZIO(
                    {
                      case _: InvalidCredentials => ZIO.succeed(unauthorized)
                      case other                 => ZIO.fail(other)
                    },
                    principal => provide(principal, run(request))
                  )
              case None if requirement.optional => run(request)
              case None                         =>
                missing match {
                  case Some(error) => ZIO.fail(error())
                  case None        => ZIO.succeed(unauthorized)
                }
            }
    }

  private def challenge(schemes: List[AuthScheme]): Response =
    Response
      .status(Status.Unauthorized)
      .addHeaders(
        Headers(
          schemes.map(s => Header.Custom("WWW-Authenticate", s.challenge))
        )
      )

  private def extract(
      schemes: List[AuthScheme],
      request: Request
  ): Option[Credentials] = {
    def authorization(prefix: String): Option[String] =
      request.rawHeader("Authorization").flatMap { value =>
        val (scheme, rest) = value.span(_ != ' ')
        if (scheme.equalsIgnoreCase(prefix)) Some(rest.trim).filter(_.nonEmpty)
        else None
      }
    schemes.iterator
      .flatMap {
        case AuthScheme.Bearer =>
          authorization("Bearer").map(Credentials.Bearer(_))
        case AuthScheme.Basic =>
          authorization("Basic").flatMap(decodeBasic)
        case AuthScheme.ApiKey(name, true, Some(scheme)) =>
          request.rawHeader(name).flatMap { value =>
            val (prefix, rest) = value.span(_ != ' ')
            if (prefix.equalsIgnoreCase(scheme))
              Some(Credentials.ApiKey(rest.trim))
            else None
          }
        case AuthScheme.ApiKey(name, true, None) =>
          request.rawHeader(name).map(Credentials.ApiKey(_))
        case AuthScheme.ApiKey(name, false, _) =>
          request.url.queryParams
            .getAll(name)
            .headOption
            .map(Credentials.ApiKey(_))
      }
      .nextOption()
  }

  private def decodeBasic(encoded: String): Option[Credentials.Basic] =
    Try(new String(Base64.getDecoder.decode(encoded), UTF_8)).toOption
      .flatMap { decoded =>
        decoded.indexOf(':') match {
          case -1    => None
          case index =>
            Some(
              Credentials.Basic(
                decoded.take(index),
                decoded.drop(index + 1)
              )
            )
        }
      }

  private def attach(
      credentials: Credentials,
      schemes: List[AuthScheme],
      outgoing: ClientMiddleware.Outgoing
  ): ClientMiddleware.Outgoing = {
    def header(name: String, value: String) =
      outgoing.copy(headers = outgoing.headers.addHeader(name, value))
    credentials match {
      case Credentials.Bearer(token) if schemes.contains(AuthScheme.Bearer) =>
        header("Authorization", s"Bearer $token")
      case Credentials.Basic(username, password)
          if schemes.contains(AuthScheme.Basic) =>
        val encoded = Base64.getEncoder
          .encodeToString(s"$username:$password".getBytes(UTF_8))
        header("Authorization", s"Basic $encoded")
      case Credentials.ApiKey(key) =>
        schemes.collectFirst { case scheme: AuthScheme.ApiKey =>
          scheme
        } match {
          case Some(AuthScheme.ApiKey(name, true, scheme)) =>
            header(name, scheme.fold(key)(s => s"$s $key"))
          case Some(AuthScheme.ApiKey(name, false, _)) =>
            outgoing.copy(url = outgoing.url.addQueryParam(name, key))
          case None => outgoing
        }
      case _ => outgoing
    }
  }
}
