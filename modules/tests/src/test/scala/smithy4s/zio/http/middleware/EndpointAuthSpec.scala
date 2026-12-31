package smithy4s.zio.http.middleware

import smithy4s.example.guarded.*
import smithy4s.zio.http.SimpleRestJsonBuilder
import zio.http.{Client, Request, Response, Routes, Status, URL}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Ref, Scope, Task, ZIO}

object EndpointAuthSpec extends ZIOSpecDefault {

  private def authenticate(seen: Ref[List[Credentials]])(
      credentials: Credentials
  ): Task[String] =
    seen.update(_ :+ credentials) *> (credentials match {
      case Credentials.Bearer("good")         => ZIO.succeed("bearer-user")
      case Credentials.ApiKey("key")          => ZIO.succeed("key-user")
      case Credentials.Basic("sam", "secret") => ZIO.succeed("sam")
      case Credentials.Bearer("denied")       =>
        ZIO.fail(Denied("token was revoked"))
      case _ => ZIO.fail(EndpointAuth.InvalidCredentials("unknown"))
    })

  private val guarded
      : ZIO[Any, Nothing, (Ref[List[Credentials]], Routes[Any, Response])] =
    Ref.make(List.empty[Credentials]).map { seen =>
      seen -> Guarded.routes(EndpointAuth.server(authenticate(seen)))
    }

  private def keyService(seen: Ref[List[Credentials]]) =
    EndpointAuth.server[Any](authenticate(seen))

  private val serverSuite = suite("server")(
    test("a protected operation without credentials is challenged") {
      for {
        (seen, routes) <- guarded
        response <- Guarded.get(routes, "/whoami")
        calls <- seen.get
      } yield assertTrue(
        response.status == Status.Unauthorized,
        response.rawHeader("WWW-Authenticate") == Some("Bearer"),
        calls.isEmpty
      )
    },
    test("valid credentials let the request through") {
      for {
        (seen, routes) <- guarded
        response <- Guarded
          .get(routes, "/whoami", "Authorization" -> "Bearer good")
        calls <- seen.get
      } yield assertTrue(
        response.status == Status.Ok,
        calls == List(Credentials.Bearer("good"))
      )
    },
    test("credentials the authenticator rejects are challenged") {
      for {
        (_, routes) <- guarded
        response <- Guarded
          .get(routes, "/whoami", "Authorization" -> "Bearer bad")
      } yield assertTrue(response.status == Status.Unauthorized)
    },
    test("a declared error from the authenticator is encoded by the protocol") {
      for {
        (_, routes) <- guarded
        response <- Guarded
          .get(routes, "/whoami", "Authorization" -> "Bearer denied")
        body <- response.body.asString
      } yield assertTrue(
        response.status == Status.Unauthorized,
        body.contains("token was revoked")
      )
    },
    test("an operation with @auth([]) is not authenticated") {
      for {
        (seen, routes) <- guarded
        response <- Guarded
          .get(routes, "/ping", "Authorization" -> "Bearer bad")
        calls <- seen.get
      } yield assertTrue(response.status == Status.Ok, calls.isEmpty)
    },
    test(
      "@optionalAuth admits anonymous requests and still checks credentials"
    ) {
      for {
        (_, routes) <- guarded
        anonymous <- Guarded.get(routes, "/peek")
        invalid <- Guarded.get(routes, "/peek", "Authorization" -> "Bearer bad")
        valid <- Guarded.get(routes, "/peek", "Authorization" -> "Bearer good")
      } yield assertTrue(
        anonymous.status == Status.Ok,
        invalid.status == Status.Unauthorized,
        valid.status == Status.Ok
      )
    },
    test("@auth selects the scheme an operation accepts") {
      for {
        (seen, routes) <- guarded
        key <- Guarded.get(routes, "/key", "X-Api-Key" -> "key")
        bearerOnKey <- Guarded.get(
          routes,
          "/key",
          "Authorization" -> "Bearer good"
        )
        basic <- Guarded.get(
          routes,
          "/basic",
          "Authorization" -> "Basic c2FtOnNlY3JldA=="
        )
        calls <- seen.get
      } yield assertTrue(
        key.status == Status.Ok,
        bearerOnKey.status == Status.Unauthorized,
        basic.status == Status.Ok,
        calls == List(
          Credentials.ApiKey("key"),
          Credentials.Basic("sam", "secret")
        )
      )
    },
    test("an API key is read from the query string or a prefixed header") {
      for {
        seen <- Ref.make(List.empty[Credentials])
        identity = Guarded.anonymous
        queryRoutes = SimpleRestJsonBuilder
          .routes(new QueryKeyService[Task] {
            def checkQueryKey(): Task[Identity] = identity
          })
          .middleware(keyService(seen))
          .makeApp
          .toOption
          .get
        schemeRoutes = SimpleRestJsonBuilder
          .routes(new SchemeKeyService[Task] {
            def checkSchemeKey(): Task[Identity] = identity
          })
          .middleware(keyService(seen))
          .makeApp
          .toOption
          .get
        query <- Guarded.get(queryRoutes, "/query-key?api_key=key")
        scheme <- Guarded.get(
          schemeRoutes,
          "/scheme-key",
          "Authorization" -> "ApiKey key"
        )
        wrongScheme <- Guarded.get(
          schemeRoutes,
          "/scheme-key",
          "Authorization" -> "Bearer key"
        )
      } yield assertTrue(
        query.status == Status.Ok,
        scheme.status == Status.Ok,
        wrongScheme.status == Status.Unauthorized
      )
    },
    test("missing credentials fail with the error given") {
      val routes = Guarded.routes(
        EndpointAuth.server(_ => ZIO.unit, Denied("sign in first"))
      )
      for {
        response <- Guarded.get(routes, "/whoami")
        body <- response.body.asString
      } yield assertTrue(
        response.status == Status.Unauthorized,
        body.contains("sign in first")
      )
    },
    test("the principal is available to the service implementation") {
      val user = EndpointAuth.principal[String]
      val impl = new Guarded.Impl(
        user.get.map(name => Identity(name.getOrElse("nobody")))
      )
      for {
        seen <- Ref.make(List.empty[Credentials])
        routes = Guarded.routes(user.server(authenticate(seen)), impl)
        authenticated <- Guarded.get(
          routes,
          "/whoami",
          "Authorization" -> "Bearer good"
        )
        named <- authenticated.body.asString
        open <- Guarded.get(routes, "/ping")
        unnamed <- open.body.asString
      } yield assertTrue(
        named.contains("bearer-user"),
        unnamed.contains("nobody")
      )
    }
  )

  private def calling(
      credentials: Credentials
  ): ZIO[Any, Nothing, (Ref[List[Request]], GuardedService[Task])] =
    Ref.make(List.empty[Request]).map { seen =>
      val http: Client = Guarded.recording(seen, _ => Guarded.identity("ok"))
      seen -> Guarded.client(http, EndpointAuth.client(credentials))
    }

  private val clientSuite = suite("client")(
    test("credentials are sent only to operations that accept them") {
      for {
        (seen, client) <- calling(Credentials.Bearer("token"))
        _ <- client.whoAmI()
        _ <- client.ping()
        _ <- client.withKey()
        requests <- seen.get
      } yield assertTrue(
        requests.map(_.rawHeader("Authorization")) ==
          List(Some("Bearer token"), None, None)
      )
    },
    test("basic credentials are encoded") {
      for {
        (seen, client) <- calling(Credentials.Basic("sam", "secret"))
        _ <- client.withBasic()
        requests <- seen.get
      } yield assertTrue(
        requests.map(_.rawHeader("Authorization")) ==
          List(Some("Basic c2FtOnNlY3JldA=="))
      )
    },
    test("an API key goes where the trait says") {
      val url = URL.decode("http://localhost").toOption.get
      for {
        seen <- Ref.make(List.empty[Request])
        http = Guarded.recording(seen, _ => Guarded.identity("ok"))
        middleware = EndpointAuth.client(Credentials.ApiKey("key"))
        header = Guarded.client(http, middleware)
        query = SimpleRestJsonBuilder(QueryKeyService)
          .client(http)
          .url(url)
          .middleware(middleware)
          .make
          .toOption
          .get
        scheme = SimpleRestJsonBuilder(SchemeKeyService)
          .client(http)
          .url(url)
          .middleware(middleware)
          .make
          .toOption
          .get
        _ <- header.withKey()
        _ <- query.checkQueryKey()
        _ <- scheme.checkSchemeKey()
        requests <- seen.get
      } yield assertTrue(
        requests(0).rawHeader("X-Api-Key") == Some("key"),
        requests(1).url.queryParams.getAll("api_key").toList == List("key"),
        requests(2).rawHeader("Authorization") == Some("ApiKey key")
      )
    },
    test("credentials are read again for every call") {
      for {
        seen <- Ref.make(List.empty[Request])
        tokens <- Ref.make(0)
        http = Guarded.recording(seen, _ => Guarded.identity("ok"))
        client = Guarded.client(
          http,
          EndpointAuth.client(
            tokens.updateAndGet(_ + 1).map(n => Credentials.Bearer(s"token-$n"))
          )
        )
        _ <- client.whoAmI()
        _ <- client.whoAmI()
        requests <- seen.get
      } yield assertTrue(
        requests.map(_.rawHeader("Authorization")) ==
          List(Some("Bearer token-1"), Some("Bearer token-2"))
      )
    }
  )

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("endpoint auth")(serverSuite, clientSuite)
}
