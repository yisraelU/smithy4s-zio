package smithy4s.zio.http.middleware

import smithy4s.zio.http.internal.EffectOps
import smithy4s.zio.http.{ServerEndpointMiddleware, ServerHandler}
import smithy4s.{Endpoint, Service}
import zio.http.Handler
import zio.{Task, ZIO}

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
  ): ServerEndpointMiddleware = flatMapErrors(f.andThen(_.pure))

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
  def flatMapErrors(
      f: PartialFunction[Throwable, Task[Throwable]]
  ): ServerEndpointMiddleware =
    new ServerEndpointMiddleware {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): ServerHandler => ServerHandler =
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
  def tapErrors(
      f: PartialFunction[Throwable, Task[Unit]]
  ): ServerEndpointMiddleware =
    new ServerEndpointMiddleware {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): ServerHandler => ServerHandler =
        _.tapErrorZIO { e =>
          if (f.isDefinedAt(e)) f(e).ignore else ZIO.unit
        }
    }

}
