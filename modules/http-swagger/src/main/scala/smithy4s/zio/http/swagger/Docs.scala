package smithy4s.zio.http.swagger

import java.io.FileNotFoundException

import smithy4s.HasId
import zio.http.*
import zio.http.codec.PathCodec

final class Docs private[swagger] (path: String, swaggerUiPath: String) {

  def withPath(path: String): Docs = new Docs(path, swaggerUiPath)

  def withSwaggerUiResources(swaggerUiPath: String): Docs =
    new Docs(path, swaggerUiPath)

  def apply(first: HasId, rest: HasId*): Routes[Any, Response] = {
    val ids = first :: rest.toList
    val specs = ids.map(id => s"${id.id.namespace}.${id.id.name}.json").toSet
    val initializer = SwaggerInit.javascript(
      ids.map(id =>
        SwaggerInit.SwaggerUrl(
          s"./specs/${id.id.namespace}.${id.id.name}.json",
          id.id.name
        )
      )
    )
    val segments = path.split('/').filter(_.nonEmpty).toList
    val root = segments.foldLeft(PathCodec.empty)(_ / PathCodec.literal(_))
    val index = "/" + (segments :+ "index.html").mkString("/")
    val toIndex = handler(Response.redirect(URL(Path(index))))

    Routes(
      Method.GET / root -> toIndex,
      Method.GET / root / "swagger-initializer.js" -> handler(
        Response(
          body = Body.fromString(initializer),
          headers = Headers(
            Header.ContentType(MediaType.application.javascript)
          )
        )
      ),
      Method.GET / root / "specs" / PathCodec.string("spec") ->
        Handler.fromFunctionHandler[(String, Request)] { case (spec, _) =>
          if (specs.contains(spec)) resource(spec)
          else notFound
        },
      Method.GET / root / PathCodec.string("file") ->
        Handler.fromFunctionHandler[(String, Request)] { case (file, _) =>
          if (file.contains("..")) notFound
          else resource(s"$swaggerUiPath/$file")
        }
    ).sandbox
  }

  private val notFound: Handler[Any, Throwable, (String, Request), Response] =
    Handler.succeed(Response.status(Status.NotFound))

  private def resource(
      name: String
  ): Handler[Any, Throwable, (String, Request), Response] =
    Handler
      .fromResource(name)
      .contramap[(String, Request)](_._2)
      .catchAll {
        case _: FileNotFoundException => notFound
        case other                    => Handler.fail(other)
      }
}
