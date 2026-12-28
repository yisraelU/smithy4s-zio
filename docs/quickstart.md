# Quickstart

This page takes you from an empty sbt module to a running ZIO Http server and a client that calls it. It follows the Smithy4s quickstart, with ZIO Http in place of http4s.

## Set up the build

Add the Smithy4s code generation plugin in `project/plugins.sbt`:

```scala
addSbtPlugin("com.disneystreaming.smithy4s" % "smithy4s-sbt-codegen" % "@SMITHY4S_VERSION@")
```

Enable the plugin on your module in `build.sbt` and add the HTTP module:

```scala
import smithy4s.codegen.Smithy4sCodegenPlugin

val example = project
  .in(file("modules/example"))
  .enablePlugins(Smithy4sCodegenPlugin)
  .settings(
    libraryDependencies ++= Seq(
      "io.github.yisraelu" %% "smithy4s-zio-http" % "@VERSION@"
    )
  )
```

## Define the API

Create `modules/example/src/main/smithy/ExampleService.smithy`:

```smithy
$version: "2.0"

namespace example.hello

use alloy#simpleRestJson

@simpleRestJson
service HelloWorldService {
    version: "1.0.0"
    operations: [Hello]
}

@http(method: "POST", uri: "/{name}", code: 200)
operation Hello {
    input: Person
    output: Greeting
}

structure Person {
    @httpLabel
    @required
    name: String

    @httpQuery("town")
    town: String
}

structure Greeting {
    @required
    message: String
}
```

Smithy4s generates the Scala code for this model the next time you compile. The package name matches the Smithy namespace, so the generated service is `example.hello.HelloWorldService`.

## Implement and serve it

Create `modules/example/src/main/scala/Main.scala`. Implement the generated `HelloWorldService` trait, turn it into routes with `SimpleRestJsonBuilder`, and hand the routes to a ZIO Http server:

```scala mdoc:silent
import example.hello._
import smithy4s.zio.http.SimpleRestJsonBuilder
import zio.{Task, ZIO, ZIOAppDefault}
import zio.http.Server

object HelloWorldImpl extends HelloWorldService[Task] {
  def hello(name: String, town: Option[String]): Task[Greeting] = ZIO.succeed {
    town match {
      case None    => Greeting(s"Hello $name!")
      case Some(t) => Greeting(s"Hello $name from $t!")
    }
  }
}

object Main extends ZIOAppDefault {

  val port = 9000

  override def run =
    // liftApp checks the protocol and returns routes that are ready to serve
    SimpleRestJsonBuilder.routes(HelloWorldImpl).liftApp.flatMap { routes =>
      zio.Console.printLine(s"Starting server on http://localhost:$port") *>
        Server.serve(routes).provide(Server.defaultWithPort(port))
    }
}
```

Start it with `sbt example/run` and call it:

```shell
curl -X POST 'http://localhost:9000/Sam?town=New%20York%20City'
```

```json
{"message":"Hello Sam from New York City!"}
```

## Call it from a client

The same generated service definition gives you a client. Each call needs a `Scope`, because the underlying ZIO Http request is scoped:

```scala mdoc:compile-only
import example.hello._
import smithy4s.zio.http._
import zio.http.{Client, URL}
import zio.{Scope, ZIO, ZIOAppDefault}

object ClientMain extends ZIOAppDefault {

  private val helloWorldClient: ZIO[Client, Throwable, HelloWorldService[ResourcefulTask]] =
    for {
      url    <- ZIO.fromEither(URL.decode("http://localhost:9000"))
      client <- ZIO.service[Client]
      hello  <- SimpleRestJsonBuilder(HelloWorldService).client(client).url(url).lift
    } yield hello

  private val program =
    for {
      hello    <- helloWorldClient
      greeting <- hello.hello("Sam", Some("New York City"))
      _        <- zio.Console.printLine(greeting.message)
    } yield ()

  override def run = program.provide(Client.default, Scope.default)
}
```

## Next steps

- [HTTP server](server.md): error handling, middleware and the builder options.
- [HTTP client](client.md): base URL and client middleware.
