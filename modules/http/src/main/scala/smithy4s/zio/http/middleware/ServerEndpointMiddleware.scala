package smithy4s.zio.http.middleware

import smithy4s.zio.http.internal.EffectOps
import smithy4s.zio.http.{
  EnvironmentServerEndpointMiddleware,
  EnvironmentServerHandler,
  ServerEndpointMiddleware,
  ServerHandler
}
import smithy4s.{Endpoint, Service}
import zio.http.{Handler, Request}
import zio.{RIO, ZIO}

object ServerEndpointMiddleware {

  trait Simple extends Endpoint.Middleware.Simple[ServerHandler]

  /**
   * Creates middleware that maps errors using a synchronous function.
   *
   * Note: Smithy4s endpoint errors (typed errors from the service definition)
   * are preserved and not transformed, as they are part of the service contract.
   *
   * @param f partial function to transform non-endpoint errors
   * @return middleware that applies the error transformation
   */
  def mapErrors(
      f: PartialFunction[Throwable, Throwable]
  ): ServerEndpointMiddleware = flatMapErrors[Any](f.andThen(_.pure))

  /**
   * Makes middleware written for handlers without an environment usable
   * with handlers that need an environment `R`.
   *
   * The environment is supplied to the wrapped handler, so the middleware
   * runs as it does on its own.
   */
  def widen[R](
      middleware: ServerEndpointMiddleware
  ): EnvironmentServerEndpointMiddleware[R] =
    new EnvironmentServerEndpointMiddleware[R] {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): EnvironmentServerHandler[R] => EnvironmentServerHandler[R] = {
        val prepared: ServerHandler => ServerHandler =
          middleware.prepare(service)(endpoint)
        handler =>
          Handler.fromFunctionZIO[Request] { request =>
            ZIO.environmentWithZIO[R] { environment =>
              ZIO.scoped[Any] {
                prepared(handler.provideEnvironment(environment))(request)
              }
            }
          }
      }
    }

  /**
   * Creates middleware that maps errors using an effectful function.
   *
   * This allows error transformation logic that may itself perform effects.
   * Smithy4s endpoint errors are preserved as they represent the service's
   * error contract.
   *
   * @param f partial function to transform non-endpoint errors (may be effectful)
   * @return middleware that applies the error transformation
   */
  def flatMapErrors[R](
      f: PartialFunction[Throwable, RIO[R, Throwable]]
  ): EnvironmentServerEndpointMiddleware[R] =
    new EnvironmentServerEndpointMiddleware[R] {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): EnvironmentServerHandler[R] => EnvironmentServerHandler[R] =
        _.catchAll {
          // Endpoint errors are part of the service contract: they stay as
          // they are so that the protocol encodes them.
          case e @ endpoint.Error(_, _)      => Handler.fail(e)
          case other if f.isDefinedAt(other) =>
            Handler.fromZIO(f(other).flatMap(ZIO.fail(_)))
          case other => Handler.fail(other)
        }
    }

  /**
   * Creates middleware that observes errors without transforming them.
   *
   * This allows running side effects (like logging) when errors occur,
   * while preserving the original error for protocol encoding.
   *
   * @param f partial function to run effects on errors
   * @return middleware that observes errors
   */
  def tapErrors[R](
      f: PartialFunction[Throwable, RIO[R, Unit]]
  ): EnvironmentServerEndpointMiddleware[R] =
    new EnvironmentServerEndpointMiddleware[R] {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): EnvironmentServerHandler[R] => EnvironmentServerHandler[R] =
        _.tapErrorZIO { e =>
          if (f.isDefinedAt(e)) f(e).ignore else ZIO.unit
        }
    }

}
