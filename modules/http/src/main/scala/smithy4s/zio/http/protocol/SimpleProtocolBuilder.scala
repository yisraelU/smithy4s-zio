package smithy4s.zio.http.protocol

import smithy4s.kinds.{BiFunctorAlgebra, FunctorAlgebra}
import smithy4s.zio.http.internal.ErrorChannels
import smithy4s.zio.http.internal.builders.client.ClientBuilder
import smithy4s.zio.http.internal.builders.server.RouterBuilder
import smithy4s.{Endpoint, ShapeTag, Transformation, UnsupportedProtocolError}
import zio.http.*
import smithy4s.zio.http.ClientIO
import zio.{RIO, Tag, Task, ZIO, ZLayer}

/**
 * Abstract construct helping the construction of routers and clients
 * for a given protocol. Upon constructing the routers/clients, it will
 * first check that they are indeed annotated with the protocol in question.
 */
abstract class SimpleProtocolBuilder[P](
    simpleProtocolCodecs: SimpleProtocolCodecs
)(implicit
    protocolTag: ShapeTag[P]
) {

  def apply[Alg[_[_, _, _, _, _]]](
      service: smithy4s.Service[Alg]
  ): ServiceBuilder[Alg] = new ServiceBuilder(service)

  /**
   * Routes for a service implementation.
   *
   * The implementation may need an environment `R`, which becomes the
   * environment of the routes.
   */
  def routes[Alg[_[_, _, _, _, _]], R](
      impl: FunctorAlgebra[Alg, RIO[R, *]]
  )(implicit
      service: smithy4s.Service[Alg]
  ): RouterBuilder[Alg, P, R] = apply(service).routes(impl)

  /**
   * Routes for a service implementation whose operations fail only with
   * the errors they declare in the Smithy model.
   *
   * Any other failure of the implementation is a defect, which the server
   * answers with a 500.
   */
  def errorAwareRoutes[Alg[_[_, _, _, _, _]], R](
      impl: BiFunctorAlgebra[Alg, ZIO[R, *, *]]
  )(implicit
      service: smithy4s.Service[Alg]
  ): RouterBuilder[Alg, P, R] = apply(service).errorAwareRoutes(impl)

  /**
   * Creates and builds routes with configuration function (http4s-style DSL).
   *
   * This allows you to configure the router inline:
   * {{{
   *   import smithy4s.zio.http.SimpleRestJsonBuilder._
   *
   *   routesWith(myServiceImpl) { builder =>
   *     builder
   *       .middleware(loggingMiddleware)
   *       .mapErrors { case e: MyError => MyMappedError(e) }
   *       .onError { case e => logError(e) }
   *   }
   * }}}
   *
   * @param impl the service implementation
   * @param configure function to configure the RouterBuilder
   * @return Either protocol error or configured routes
   */
  def routesWith[Alg[_[_, _, _, _, _]], R](
      impl: FunctorAlgebra[Alg, RIO[R, *]]
  )(
      configure: RouterBuilder[Alg, P, R] => RouterBuilder[Alg, P, R]
  )(implicit
      service: smithy4s.Service[Alg]
  ): Either[UnsupportedProtocolError, Routes[R, Throwable]] =
    configure(routes(impl)).make

  /**
   * Creates and builds sandboxed routes with configuration function.
   *
   * Returns Routes ready to pass to Server.serve.
   *
   * {{{
   *   import smithy4s.zio.http.SimpleRestJsonBuilder._
   *
   *   routesAppWith(myServiceImpl) { builder =>
   *     builder.middleware(loggingMiddleware)
   *   }
   * }}}
   *
   * @param impl the service implementation
   * @param configure function to configure the RouterBuilder
   * @return Either protocol error or sandboxed Routes ready for serving
   */
  def routesAppWith[Alg[_[_, _, _, _, _]], R](
      impl: FunctorAlgebra[Alg, RIO[R, *]]
  )(
      configure: RouterBuilder[Alg, P, R] => RouterBuilder[Alg, P, R]
  )(implicit
      service: smithy4s.Service[Alg]
  ): Either[UnsupportedProtocolError, Routes[R, Response]] =
    configure(routes(impl)).makeApp

  class ServiceBuilder[
      Alg[_[_, _, _, _, _]]
  ] private[http] (val service: smithy4s.Service[Alg]) {
    self =>

    def routes[R](
        impl: FunctorAlgebra[Alg, RIO[R, *]]
    ): RouterBuilder[Alg, P, R] =
      new RouterBuilder[Alg, P, R](
        protocolTag,
        simpleProtocolCodecs,
        service,
        impl,
        PartialFunction.empty,
        Endpoint.Middleware.noop
      )

    def errorAwareRoutes[R](
        impl: BiFunctorAlgebra[Alg, ZIO[R, *, *]]
    ): RouterBuilder[Alg, P, R] = {
      implicit val alg: smithy4s.Service[Alg] = service
      routes(
        Transformation
          .service_absorbError_transformation[Alg, ZIO[R, *, *], RIO[R, *]]
          .apply(ErrorChannels.absorb[R], impl)
      )
    }

    def client(client: Client) =
      new ClientBuilder[Alg, P](simpleProtocolCodecs, client, service)

    def clientLayer(url: URL)(implicit
        tag: Tag[service.Impl[Task]]
    ): ZLayer[Client, UnsupportedProtocolError, service.Impl[Task]] =
      ZLayer.fromZIO(
        ZIO.serviceWithZIO[Client](client(_).url(url).lift)
      )

    def errorAwareClientLayer(url: URL)(implicit
        tag: Tag[service.ErrorAware[ClientIO]]
    ): ZLayer[
      Client,
      UnsupportedProtocolError,
      service.ErrorAware[ClientIO]
    ] =
      ZLayer.fromZIO(
        ZIO.serviceWithZIO[Client](client(_).url(url).liftErrorAware)
      )

  }
}
