package smithy4s.zio.http.middleware

import smithy4s.zio.http.middleware.internal.{
  ClientMiddleware,
  ServerMiddleware
}
import smithy4s.zio.http.{
  ClientEndpointMiddleware,
  EnvironmentServerEndpointMiddleware
}
import zio.{Duration, ZIO}

import scala.util.control.NoStackTrace

object EndpointTimeout {

  final case class TimedOut(endpoint: EndpointInfo, after: Duration)
      extends RuntimeException(
        s"${endpoint.name} did not complete within ${after.toMillis} ms"
      )
      with NoStackTrace

  def server[R](duration: Duration): EnvironmentServerEndpointMiddleware[R] =
    serverWith[R](_ => Some(duration))

  def serverWith[R](
      duration: EndpointInfo => Option[Duration]
  ): EnvironmentServerEndpointMiddleware[R] =
    ServerMiddleware[R] { (info, _) => run =>
      duration(info) match {
        case Some(limit) => request => limited(run(request), info, limit)
        case None        => run
      }
    }

  def client(duration: Duration): ClientEndpointMiddleware =
    clientWith(_ => Some(duration))

  def clientWith(
      duration: EndpointInfo => Option[Duration]
  ): ClientEndpointMiddleware =
    ClientMiddleware { info => run =>
      duration(info) match {
        case Some(limit) => outgoing => limited(run(outgoing), info, limit)
        case None        => run
      }
    }

  private def limited[R, A](
      effect: ZIO[R, Throwable, A],
      info: EndpointInfo,
      limit: Duration
  ): ZIO[R, Throwable, A] =
    effect.timeoutFail(TimedOut(info, limit))(limit)
}
