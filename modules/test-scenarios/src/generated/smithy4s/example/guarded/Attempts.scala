package smithy4s.example.guarded

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.schema.Schema.int
import smithy4s.schema.Schema.struct

final case class Attempts(attempts: Int)

object Attempts extends ShapeTag.Companion[Attempts] {
  val id: ShapeId = ShapeId("smithy4s.example.guarded", "Attempts")

  val hints: Hints = Hints.empty

  // constructor using the original order from the spec
  private def make(attempts: Int): Attempts = Attempts(attempts)

  implicit val schema: Schema[Attempts] = struct[Attempts](
    int.required[Attempts]("attempts", _.attempts),
  )(make).withId(id).addHints(hints)
}
