package smithy4s.zio.http.middleware.internal

import smithy4s.zio.http.ClientEndpointMiddleware
import smithy4s.zio.http.middleware.{EndpointInfo, Outcome}
import smithy4s.{Endpoint, Service}
import zio.http.*
import zio.{Scope, Task, Trace, ZIO}

private[middleware] object ClientMiddleware {

  final case class Outgoing(method: Method, url: URL, headers: Headers)

  type Run = Outgoing => Task[Response]

  val classify: Throwable => Outcome = Outcome.Failure(_)

  def apply(build: EndpointInfo => Run => Run): ClientEndpointMiddleware =
    new ClientEndpointMiddleware {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): Client => Client = {
        val wrap = build(
          EndpointInfo(service.id, endpoint.id, service.hints, endpoint.hints)
        )
        client =>
          client.transform(
            client.bodyEncoder,
            client.bodyDecoder,
            new WrappedDriver(client.driver, wrap)
          )
      }
    }

  private final class WrappedDriver(
      underlying: ZClient.Driver[Any, Scope, Throwable],
      wrap: Run => Run
  ) extends ZClient.Driver[Any, Scope, Throwable] {

    def request(
        version: Version,
        method: Method,
        url: URL,
        headers: Headers,
        body: Body,
        sslConfig: Option[ClientSSLConfig],
        proxy: Option[Proxy]
    )(implicit trace: Trace): ZIO[Scope, Throwable, Response] =
      ZIO.scopeWith { scope =>
        val run: Run = outgoing =>
          scope.extend[Any](
            underlying.request(
              version,
              outgoing.method,
              outgoing.url,
              outgoing.headers,
              body,
              sslConfig,
              proxy
            )
          )
        wrap(run)(Outgoing(method, url, headers))
      }

    def socket[Env1](
        version: Version,
        url: URL,
        headers: Headers,
        app: WebSocketApp[Env1]
    )(implicit
        trace: Trace,
        ev: Scope =:= Scope
    ): ZIO[Env1 & Scope, Throwable, Response] =
      underlying.socket(version, url, headers, app)
  }
}
