package smithy4s.zio.http.middleware

import smithy4s.example.guarded.*
import smithy4s.zio.http.{
  ClientEndpointMiddleware,
  ServerEndpointMiddleware,
  SimpleRestJsonBuilder
}
import zio.http.*
import zio.{Ref, Scope, Task, Trace, UIO, ZIO}

object Guarded {

  val anonymous: Task[Identity] = ZIO.succeed(Identity("anonymous"))

  class Impl(identity: Task[Identity] = anonymous)
      extends GuardedService[Task] {
    def whoAmI(): Task[Identity] = identity
    def ping(): Task[Identity] = identity
    def peek(): Task[Identity] = identity
    def withKey(): Task[Identity] = identity
    def withBasic(): Task[Identity] = identity
    def putThing(id: String): Task[Attempts] = ZIO.succeed(Attempts(1))
    def createThing(): Task[Attempts] = ZIO.succeed(Attempts(1))
    def slow(): Task[Identity] = ZIO.never
  }

  def routes(
      middleware: ServerEndpointMiddleware,
      impl: GuardedService[Task] = new Impl()
  ): Routes[Any, Response] =
    SimpleRestJsonBuilder
      .routes(impl)
      .middleware(middleware)
      .makeApp
      .toOption
      .get

  def get(
      routes: Routes[Any, Response],
      path: String,
      headers: (String, String)*
  ): ZIO[Scope, Nothing, Response] =
    routes.runZIO(
      Request
        .get(URL.decode(path).toOption.get)
        .addHeaders(Headers(headers.map { case (name, value) =>
          Header.Custom(name, value)
        }))
    )

  def inProcess(
      respond: Request => ZIO[Scope, Throwable, Response]
  ): Client =
    ZClient.fromDriver(new ZClient.Driver[Any, Scope, Throwable] {
      def request(
          version: Version,
          method: Method,
          url: URL,
          headers: Headers,
          body: Body,
          sslConfig: Option[ClientSSLConfig],
          proxy: Option[Proxy]
      )(implicit trace: Trace): ZIO[Scope, Throwable, Response] =
        respond(
          Request(
            version = version,
            method = method,
            url = url,
            headers = headers,
            body = body
          )
        )

      def socket[Env1](
          version: Version,
          url: URL,
          headers: Headers,
          app: WebSocketApp[Env1]
      )(implicit
          trace: Trace,
          ev: Scope =:= Scope
      ): ZIO[Env1 & Scope, Throwable, Response] =
        ZIO.die(new UnsupportedOperationException("socket"))
    })

  def recording(
      seen: Ref[List[Request]],
      respond: Request => ZIO[Scope, Throwable, Response]
  ): Client =
    inProcess(request => seen.update(_ :+ request) *> respond(request))

  def identity(name: String): UIO[Response] =
    ZIO.succeed(Response.json(s"""{"name":"$name"}"""))

  def client(
      http: Client,
      middleware: ClientEndpointMiddleware
  ): GuardedService[Task] =
    SimpleRestJsonBuilder(GuardedService)
      .client(http)
      .url(URL.decode("http://localhost").toOption.get)
      .middleware(middleware)
      .make
      .toOption
      .get
}
