package smithy4s.zio.http.internal.builders.server

import smithy4s.capability.MonadThrowLike
import smithy4s.http.{HttpEndpoint, HttpUnaryServerRouter, PathSegment}
import smithy4s.kinds.FunctorAlgebra
import smithy4s.zio.http.internal.{
  ProtocolErrors,
  fromSmithy4sHttpMethod,
  tagRequest,
  toSmithy4sHttpMethod,
  toSmithy4sHttpUri,
  zioMonadThrowLike
}
import smithy4s.zio.http.middleware.ServerEndpointMiddleware
import smithy4s.zio.http.protocol.SimpleProtocolCodecs
import smithy4s.zio.http.EnvironmentServerEndpointMiddleware
import smithy4s.{ShapeTag, UnsupportedProtocolError, checkProtocol}
import zio.http.*
import zio.http.codec.PathCodec
import zio.{EnvironmentTag, HasNoScope, IO, RIO, ZIO}

/**
 * Builds the routes of a service.
 *
 * `R` is the environment the service implementation and the middleware
 * need to answer a request. It is the environment of the routes built.
 */
class RouterBuilder[
    Alg[_[_, _, _, _, _]],
    P,
    R
] private[http] (
    protocolTag: ShapeTag[P],
    simpleProtocolCodecs: SimpleProtocolCodecs,
    service: smithy4s.Service[Alg],
    impl: FunctorAlgebra[Alg, RIO[R, *]],
    fe: PartialFunction[Throwable, RIO[R, Throwable]],
    middleware: EnvironmentServerEndpointMiddleware[R],
    onError: PartialFunction[Throwable, RIO[R, Unit]] = PartialFunction.empty,
    encodeErrorsBeforeMiddleware: Boolean = false
) {

  private def copy(
      fe: PartialFunction[Throwable, RIO[R, Throwable]] = fe,
      middleware: EnvironmentServerEndpointMiddleware[R] = middleware,
      onError: PartialFunction[Throwable, RIO[R, Unit]] = onError,
      encodeErrorsBeforeMiddleware: Boolean = encodeErrorsBeforeMiddleware
  ): RouterBuilder[Alg, P, R] =
    new RouterBuilder(
      protocolTag,
      simpleProtocolCodecs,
      service,
      impl,
      fe,
      middleware,
      onError,
      encodeErrorsBeforeMiddleware
    )

  def mapErrors(
      fe: PartialFunction[Throwable, Throwable]
  ): RouterBuilder[Alg, P, R] =
    copy(fe = fe andThen (e => ZIO.succeed(e)))

  def flatMapErrors(
      fe: PartialFunction[Throwable, RIO[R, Throwable]]
  ): RouterBuilder[Alg, P, R] = copy(fe = fe)

  def middleware(
      mid: EnvironmentServerEndpointMiddleware[R]
  ): RouterBuilder[Alg, P, R] = copy(middleware = mid)

  def onError(
      callback: PartialFunction[Throwable, RIO[R, Unit]]
  ): RouterBuilder[Alg, P, R] = copy(onError = callback)

  /**
   * When enabled, endpoint errors are encoded into responses before the
   * middleware runs, so middleware observes them as responses rather than
   * as failures. Disabled by default.
   */
  def withEncodeErrorsBeforeMiddleware(
      enabled: Boolean
  ): RouterBuilder[Alg, P, R] = copy(encodeErrorsBeforeMiddleware = enabled)

  def make: Either[UnsupportedProtocolError, Routes[R, Throwable]] =
    checkProtocol(service, protocolTag).left
      .map { error =>
        ProtocolErrors.enrich(error, service, protocolTag, isClient = false)
      }
      // Making sure the router is evaluated lazily, so that all the compilation inside it
      // doesn't happen in case of a missing protocol
      .map { _ =>
        implicit val monadThrow: MonadThrowLike[RIO[R, *]] =
          zioMonadThrowLike[R]
        val errorHandler: EnvironmentServerEndpointMiddleware[R] =
          ServerEndpointMiddleware.flatMapErrors(fe)
        // Apply error handler before and after user middleware
        // First: transforms service errors (allows non-contract → contract error conversion)
        // Second: handles errors thrown by middleware itself
        val finalMiddleware: EnvironmentServerEndpointMiddleware[R] =
          errorHandler.andThen(middleware).andThen(errorHandler)

        val router: Request => Option[RIO[R, Response]] =
          HttpUnaryServerRouter(service, encodeErrorsBeforeMiddleware, onError)(
            impl,
            simpleProtocolCodecs.makeServerCodecs,
            finalMiddleware.biject[Request => RIO[R, Response]](handler =>
              (request: Request) => ZIO.scoped[R](handler(request))
            )(Handler.fromFunctionZIO[Request](_)),
            getMethod =
              (request: Request) => toSmithy4sHttpMethod(request.method),
            getUri = (request: Request) => toSmithy4sHttpUri(request.url, None),
            addDecodedPathParams =
              (request: Request, pathParams) => tagRequest(request, pathParams)
          )

        val ir: Request => RIO[R, Response] =
          router(_).getOrElse(ZIO.succeed(Response.status(Status.NotFound)))
        endpointRoutes(ir)
      }

  /**
   * One route per endpoint, each declaring the endpoint's method and path.
   *
   * Declaring the patterns lets zio-http tell these routes apart from others
   * they are combined with (`++`), so that a request for another service's
   * path is passed to that service. Matching and decoding of the request is
   * still done by the smithy4s router behind every route.
   */
  private def endpointRoutes(
      handle: Request => RIO[R, Response]
  ): Routes[R, Throwable] = {
    val patterns = service.endpoints.toList.flatMap { endpoint =>
      HttpEndpoint.cast(endpoint.schema).toOption.map { httpEndpoint =>
        RoutePattern(
          fromSmithy4sHttpMethod(httpEndpoint.method),
          pathCodec(httpEndpoint.path)
        )
      }
    }.distinct
    val handler: Handler[R, Throwable, (Unit, Request), Response] =
      Handler.fromFunctionZIO[(Unit, Request)](in => handle(in._2))
    Routes.fromIterable(patterns.map(Route.route(_)(handler)))
  }

  // Path parameters are extracted by smithy4s, so every segment is matched
  // without capturing a value.
  private def pathCodec(segments: List[PathSegment]): PathCodec[Unit] = {
    def append(prefix: PathCodec[Unit], next: PathCodec[Unit]) = prefix / next
    val (plain, greedy) = segments.span {
      case PathSegment.GreedySegment(_) => false
      case _                            => true
    }
    val prefix = plain.foldLeft(PathCodec.empty) {
      case (acc, PathSegment.StaticSegment(value)) =>
        append(acc, PathCodec.literal(value))
      case (acc, segment) =>
        val name = segment match {
          case PathSegment.LabelSegment(label) => label
          case other                           => other.toString
        }
        append(acc, PathCodec.string(name).transform(_ => ())(_ => ""))
    }
    // A greedy label takes the rest of the path, including what follows it
    if (greedy.isEmpty) prefix
    else append(prefix, PathCodec.trailing.transform(_ => ())(_ => Path.empty))
  }

  def lift: IO[UnsupportedProtocolError, Routes[R, Throwable]] =
    ZIO.fromEither(make)

  /**
   * Builds the routes and sandboxes them, converting errors to HTTP responses.
   * This is a convenience method equivalent to `make.map(_.sandbox)`.
   *
   * The sandboxed routes are ready to be passed to `Server.serve` without
   * additional error handling.
   *
   * @return Either a protocol error or sandboxed routes ready for serving
   */
  def makeApp: Either[UnsupportedProtocolError, Routes[R, Response]] =
    make.map(_.sandbox)

  /**
   * Effectful version of `makeApp` that returns a ZIO effect.
   * Builds the routes and sandboxes them, converting errors to HTTP responses.
   *
   * @return ZIO effect that produces sandboxed routes ready for serving
   */
  def liftApp: IO[UnsupportedProtocolError, Routes[R, Response]] =
    ZIO.fromEither(makeApp)

  def serve(implicit
      tag: EnvironmentTag[R],
      noScope: HasNoScope[R]
  ): ZIO[R & Server, UnsupportedProtocolError, Nothing] =
    liftApp.flatMap(routes => Server.serve[R](routes))
}
