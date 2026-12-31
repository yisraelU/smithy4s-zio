package smithy4s.example.guarded

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.Smithy4sThrowable
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class Denied(message: String) extends Smithy4sThrowable {
  override def getMessage(): String = message
}

object Denied extends ShapeTag.Companion[Denied] {
  val id: ShapeId = ShapeId("smithy4s.example.guarded", "Denied")

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("smithy.api", "error"), smithy4s.Document.fromString("client")),
    Hints.dynamic(ShapeId("smithy.api", "httpError"), smithy4s.Document.fromLong(401L)),
  )

  // constructor using the original order from the spec
  private def make(message: String): Denied = Denied(message)

  implicit val schema: Schema[Denied] = struct[Denied](
    string.required[Denied]("message", _.message),
  )(make).withId(id).addHints(hints)
}
