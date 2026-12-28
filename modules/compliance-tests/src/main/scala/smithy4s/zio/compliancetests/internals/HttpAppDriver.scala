package smithy4s.zio.compliancetests.internals

import zio.*
import zio.http.ZClient.Driver
import zio.http.{
  Body,
  ClientSSLConfig,
  Headers,
  Method,
  Request,
  Response,
  Routes,
  URL,
  Version,
  WebSocketApp
}

class HttpAppDriver(app: Routes[Any, Response])
    extends Driver[Any, Scope, Throwable] {
  override def request(
      version: Version,
      method: Method,
      url: URL,
      headers: Headers,
      body: Body,
      sslConfig: Option[ClientSSLConfig],
      proxy: Option[http.Proxy]
  )(implicit trace: Trace): ZIO[Any, Throwable, Response] = {
    // The network layer derives Content-Length from the body, so the request
    // the app observes carries it, as it would over the wire.
    val wireHeaders = body.knownContentLength match {
      case Some(length) if length > 0 && !headers.contains("Content-Length") =>
        headers.addHeader("Content-Length", length.toString)
      case _ => headers
    }
    ZIO.scoped {
      app(Request(version, method, url, wireHeaders, body, None))
        .mapError(e => new RuntimeException(e.toString))
    }
  }

  override def socket[Env1 <: Any](
      version: Version,
      url: URL,
      headers: Headers,
      app: WebSocketApp[Env1]
  )(implicit
      trace: Trace,
      ev: Scope =:= Scope
  ): ZIO[Env1 & Scope, Throwable, Response] = ZIO.never
}
