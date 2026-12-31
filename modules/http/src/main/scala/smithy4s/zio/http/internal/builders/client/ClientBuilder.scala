package smithy4s.zio.http.internal.builders.client

import smithy4s.client.UnaryClientCompiler
import smithy4s.zio.http.internal.{
  ErrorChannels,
  ProtocolErrors,
  ZHttpToSmithy4sClient,
  zioMonadThrowLike
}
import smithy4s.zio.http.protocol.SimpleProtocolCodecs
import smithy4s.zio.http.{ClientEndpointMiddleware, ClientIO}
import smithy4s.{
  Endpoint,
  ShapeTag,
  Transformation,
  UnsupportedProtocolError,
  checkProtocol
}
import zio.http.{Client, Response, URL}
import zio.{IO, Layer, Tag, Task, ZIO, ZLayer}

class ClientBuilder[
    Alg[_[_, _, _, _, _]],
    P
] private[http] (
    simpleProtocolCodecs: SimpleProtocolCodecs,
    client: Client,
    val service: smithy4s.Service[Alg],
    url: URL = URL
      .decode("http://localhost:8080")
      .getOrElse(throw new Exception("Invalid URL")),
    middleware: ClientEndpointMiddleware = Endpoint.Middleware.noop[Client]
)(implicit protocolTag: ShapeTag[P]) {

  def url(url: URL): ClientBuilder[Alg, P] =
    new ClientBuilder[Alg, P](
      simpleProtocolCodecs,
      this.client,
      this.service,
      url,
      this.middleware
    )

  def middleware(
      mid: ClientEndpointMiddleware
  ): ClientBuilder[Alg, P] =
    new ClientBuilder[Alg, P](
      simpleProtocolCodecs,
      this.client,
      this.service,
      this.url,
      mid
    )

  def make: Either[UnsupportedProtocolError, service.Impl[Task]] = {

    checkProtocol(service, protocolTag).left
      .map { error =>
        ProtocolErrors.enrich(error, service, protocolTag, isClient = true)
      }
      // Making sure the router is evaluated lazily, so that all the compilation inside it
      // doesn't happen in case of a missing protocol
      .map { _ =>
        service.impl {
          implicit val monadThrow = zioMonadThrowLike[Any]
          UnaryClientCompiler(
            service,
            client,
            (client: Client) => ZHttpToSmithy4sClient(client),
            simpleProtocolCodecs.makeClientCodecs(url),
            middleware,
            (response: Response) => !response.status.isError
          )
        }
      }
  }

  def lift: IO[UnsupportedProtocolError, service.Impl[Task]] =
    ZIO.fromEither(make)

  /**
   * A client whose calls fail with a [[smithy4s.zio.http.ClientError]],
   * which tells the errors an operation declares apart from every other
   * failure.
   */
  def makeErrorAware
      : Either[UnsupportedProtocolError, service.ErrorAware[ClientIO]] =
    make.map { impl =>
      implicit val alg: smithy4s.Service[Alg] = service
      Transformation
        .service_surfaceError_transformation[Alg, Task, ClientIO]
        .apply(ErrorChannels.surface, impl)
    }

  def liftErrorAware
      : IO[UnsupportedProtocolError, service.ErrorAware[ClientIO]] =
    ZIO.fromEither(makeErrorAware)

  def layer(implicit
      tag: Tag[service.Impl[Task]]
  ): Layer[UnsupportedProtocolError, service.Impl[Task]] =
    ZLayer.fromZIO(lift)

  def errorAwareLayer(implicit
      tag: Tag[service.ErrorAware[ClientIO]]
  ): Layer[UnsupportedProtocolError, service.ErrorAware[ClientIO]] =
    ZLayer.fromZIO(liftErrorAware)
}
