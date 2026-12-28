package smithy4s.zio.examples.todo

import example.todo.Todo
import example.todo.TodoServiceGen.serviceInstance
import smithy4s.zio.examples.todo.impl.{
  ErrorAwareToDoImpl,
  InMemoryDatabase,
  PrimaryKeyGen
}
import smithy4s.zio.http.SimpleRestJsonBuilder
import zio.http.Server
import zio.{Scope, ZIO, ZIOAppArgs, ZIOAppDefault}

/** Serves the todo service from an implementation with typed errors. */
object ErrorAwareServerExample extends ZIOAppDefault {

  private val port = 8091

  private val app =
    for {
      db <- InMemoryDatabase.make[Todo](PrimaryKeyGen.default())
      routes <- SimpleRestJsonBuilder
        .errorAwareRoutes(new ErrorAwareToDoImpl(db, "http://localhost/todos"))
        .liftApp
      _ <- zio.Console.printLine(s"Server ready at http://localhost:$port")
    } yield routes

  override def run: ZIO[Any & ZIOAppArgs & Scope, Throwable, Nothing] =
    app.flatMap(Server.serve(_).provide(Server.defaultWithPort(port)))
}
