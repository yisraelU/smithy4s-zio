package smithy4s.zio.examples.todo.impl

import example.todo.*
import example.todo.TodoServiceOperation.{
  DeleteTodoError,
  GetTodoError,
  UpdateTodoError
}
import zio.{IO, UIO, ZIO}

/**
 * The todo service with the errors of each operation in the error channel.
 *
 * An operation can only fail with the errors its Smithy model declares, so
 * a failure of the database, which no operation declares, is a defect.
 */
class ErrorAwareToDoImpl(database: Database[Todo], host: String)
    extends TodoService.ErrorAware[IO] {

  private def notFound(id: Id): TodoNotFound =
    TodoNotFound(s"Todo with id ${id.value} not found")

  private def find[E](id: Id)(onMissing: TodoNotFound => E): IO[E, Todo] =
    database
      .get(id.value)
      .orDie
      .someOrFail(onMissing(notFound(id)))

  override def healthCheck(): UIO[Status] = ZIO.succeed(Status("OK"))

  override def createTodo(
      title: Title,
      order: Option[Order],
      description: Option[TodoDescription]
  ): UIO[Todo] =
    database.insert { id =>
      Todo(
        id = Id(id),
        title = title,
        order = order,
        description = description,
        url = Url(s"$host/$id"),
        completed = false
      )
    }.orDie

  override def getTodo(id: Id): IO[GetTodoError, Todo] =
    find(id)(GetTodoError.TodoNotFoundCase(_))

  override def updateTodo(
      id: Id,
      title: Option[Title],
      order: Option[Order],
      description: Option[TodoDescription],
      completed: Option[Boolean]
  ): IO[UpdateTodoError, Todo] =
    for {
      todo <- find(id)(UpdateTodoError.TodoNotFoundCase(_))
      updated = todo.copy(
        title = title.getOrElse(todo.title),
        order = order.orElse(todo.order),
        description = description.orElse(todo.description),
        completed = completed.getOrElse(todo.completed)
      )
      _ <- database.update(id.value, updated).orDie
    } yield updated

  override def deleteTodo(id: Id): IO[DeleteTodoError, Unit] =
    find(id)(DeleteTodoError.TodoNotFoundCase(_)) *>
      database.delete(id.value).orDie

  override def deleteAll(): UIO[Unit] = database.deleteAll().orDie

  override def listTodos(): UIO[ListTodosOutput] =
    database.list().orDie.map(ListTodosOutput(_))

  override def apiVersion(): UIO[ApiVersionOutput] =
    ZIO.succeed(ApiVersionOutput("1.0"))
}
