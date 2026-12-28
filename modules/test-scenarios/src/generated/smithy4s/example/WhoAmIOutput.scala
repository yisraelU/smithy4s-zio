package smithy4s.example

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class WhoAmIOutput(name: String)

object WhoAmIOutput extends ShapeTag.Companion[WhoAmIOutput] {
  val id: ShapeId = ShapeId("smithy4s.example", "WhoAmIOutput")

  val hints: Hints = Hints.empty

  // constructor using the original order from the spec
  private def make(name: String): WhoAmIOutput = WhoAmIOutput(name)

  implicit val schema: Schema[WhoAmIOutput] = struct[WhoAmIOutput](
    string.required[WhoAmIOutput]("name", _.name),
  )(make).withId(id).addHints(hints)
}
