package smithy4s.zio.http.middleware.internal

import smithy4s.http.HttpContractError
import smithy4s.zio.http.middleware.{EndpointInfo, Outcome}
import smithy4s.zio.http.{
  EnvironmentServerEndpointMiddleware,
  EnvironmentServerHandler
}
import smithy4s.{Endpoint, Service}
import zio.ZIO
import zio.http.{Handler, Request, Response}

private[middleware] object ServerMiddleware {

  type Run[R] = Request => ZIO[R, Throwable, Response]

  def apply[R](
      build: (EndpointInfo, Throwable => Outcome) => Run[R] => Run[R]
  ): EnvironmentServerEndpointMiddleware[R] =
    new EnvironmentServerEndpointMiddleware[R] {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): EnvironmentServerHandler[R] => EnvironmentServerHandler[R] = {
        val info = EndpointInfo(
          service.id,
          endpoint.id,
          service.hints,
          endpoint.hints
        )
        val classify: Throwable => Outcome = {
          case error @ endpoint.Error(_, _) => Outcome.DeclaredError(error)
          case error: HttpContractError     => Outcome.InvalidRequest(error)
          case error                        => Outcome.Failure(error)
        }
        val wrap = build(info, classify)
        handler =>
          Handler.fromFunctionZIO[Request](
            wrap(request => ZIO.scoped[R](handler(request)))
          )
      }
    }
}
