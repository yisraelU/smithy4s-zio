package smithy4s.example

import smithy4s.Endpoint
import smithy4s.Hints
import smithy4s.Schema
import smithy4s.Service
import smithy4s.ShapeId
import smithy4s.Transformation
import smithy4s.kinds.BiFunctorAlgebra
import smithy4s.kinds.FunctorAlgebra
import smithy4s.kinds.PolyFunction5
import smithy4s.kinds.toPolyFunction5.const5
import smithy4s.schema.ErrorSchema
import smithy4s.schema.OperationSchema
import smithy4s.schema.Schema.bijection
import smithy4s.schema.Schema.union
import smithy4s.schema.Schema.unit

trait LibraryServiceGen[F[_, _, _, _, _]] {
  self =>

  /** HTTP GET /books/{id} */
  def getBook(id: String): F[GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing]
  /** HTTP GET /whoami */
  def whoAmI(): F[Unit, Nothing, WhoAmIOutput, Nothing, Nothing]

}

object LibraryServiceGen extends Service.Mixin[LibraryServiceGen, LibraryServiceOperation] {

  val id: ShapeId = ShapeId("smithy4s.example", "LibraryService")
  val version: String = "0.0.1"

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("alloy", "simpleRestJson"), smithy4s.Document.obj()),
  )

  def apply[F[_]](implicit F: Impl[F]): F.type = F

  object ErrorAware {
    def apply[F[_, _]](implicit F: ErrorAware[F]): F.type = F
    type Default[F[+_, +_]] = Constant[smithy4s.kinds.stubs.Kind2[F]#toKind5]
  }

  val endpoints: Vector[smithy4s.Endpoint[LibraryServiceOperation, ?, ?, ?, ?, ?]] = Vector(
    LibraryServiceOperation.GetBook,
    LibraryServiceOperation.WhoAmI,
  )

  def input[I, E, O, SI, SO](op: LibraryServiceOperation[I, E, O, SI, SO]): I = op.input
  def ordinal[I, E, O, SI, SO](op: LibraryServiceOperation[I, E, O, SI, SO]): Int = op.ordinal
  override def endpoint[I, E, O, SI, SO](op: LibraryServiceOperation[I, E, O, SI, SO]) = op.endpoint
  class Constant[P[-_, +_, +_, +_, +_]](value: P[Any, Nothing, Nothing, Nothing, Nothing]) extends LibraryServiceOperation.Transformed[LibraryServiceOperation, P](reified, const5(value))
  type Default[F[+_]] = Constant[smithy4s.kinds.stubs.Kind1[F]#toKind5]
  def reified: LibraryServiceGen[LibraryServiceOperation] = LibraryServiceOperation.reified
  def mapK5[P[_, _, _, _, _], P1[_, _, _, _, _]](alg: LibraryServiceGen[P], f: PolyFunction5[P, P1]): LibraryServiceGen[P1] = new LibraryServiceOperation.Transformed(alg, f)
  def fromPolyFunction[P[_, _, _, _, _]](f: PolyFunction5[LibraryServiceOperation, P]): LibraryServiceGen[P] = new LibraryServiceOperation.Transformed(reified, f)
  def toPolyFunction[P[_, _, _, _, _]](impl: LibraryServiceGen[P]): PolyFunction5[LibraryServiceOperation, P] = LibraryServiceOperation.toPolyFunction(impl)

  type GetBookError = LibraryServiceOperation.GetBookError
  val GetBookError = LibraryServiceOperation.GetBookError

  implicit final class TransformFunctorOps[F[_]](private val alg: FunctorAlgebra[LibraryServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[FunctorAlgebra[LibraryServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformBifunctorOps[F[_, _]](private val alg: BiFunctorAlgebra[LibraryServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[BiFunctorAlgebra[LibraryServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformOps[F[_, _, _, _, _]](private val alg: LibraryServiceGen[F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[LibraryServiceGen[F]] = Transformation.of(alg)
  }
}

sealed trait LibraryServiceOperation[Input, Err, Output, StreamedInput, StreamedOutput] {
  def run[F[_, _, _, _, _]](impl: LibraryServiceGen[F]): F[Input, Err, Output, StreamedInput, StreamedOutput]
  def ordinal: Int
  def input: Input
  def endpoint: Endpoint[LibraryServiceOperation, Input, Err, Output, StreamedInput, StreamedOutput]
}

object LibraryServiceOperation {

  object reified extends LibraryServiceGen[LibraryServiceOperation] {
    def getBook(id: String): GetBook = GetBook(GetBookInput(id))
    def whoAmI(): WhoAmI = WhoAmI()
  }
  class Transformed[P[_, _, _, _, _], P1[_ ,_ ,_ ,_ ,_]](alg: LibraryServiceGen[P], f: PolyFunction5[P, P1]) extends LibraryServiceGen[P1] {
    def getBook(id: String): P1[GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing] = f[GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing](this.alg.getBook(id))
    def whoAmI(): P1[Unit, Nothing, WhoAmIOutput, Nothing, Nothing] = f[Unit, Nothing, WhoAmIOutput, Nothing, Nothing](this.alg.whoAmI())
  }

  def toPolyFunction[P[_, _, _, _, _]](impl: LibraryServiceGen[P]): PolyFunction5[LibraryServiceOperation, P] = new PolyFunction5[LibraryServiceOperation, P] {
    def apply[I, E, O, SI, SO](op: LibraryServiceOperation[I, E, O, SI, SO]): P[I, E, O, SI, SO] = op.run(impl) 
  }
  final case class GetBook(input: GetBookInput) extends LibraryServiceOperation[GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: LibraryServiceGen[F]): F[GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing] = impl.getBook(input.id)
    def ordinal: Int = 0
    def endpoint: smithy4s.Endpoint[LibraryServiceOperation,GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing] = GetBook
  }
  object GetBook extends smithy4s.Endpoint[LibraryServiceOperation,GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing] {
    val schema: OperationSchema[GetBookInput, LibraryServiceOperation.GetBookError, Book, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example", "GetBook"))
      .withInput(GetBookInput.schema)
      .withError(GetBookError.errorSchema)
      .withOutput(Book.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/books/{id}"))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: GetBookInput): GetBook = GetBook(input)
  }
  sealed trait GetBookError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: GetBookError = this
    def $ordinal: Int

    object project {
      def bookCheckedOut: Option[BookCheckedOut] = GetBookError.BookCheckedOutCase.alt.project.lift(self).map(_.bookCheckedOut)
      def bookNotFound: Option[BookNotFound] = GetBookError.BookNotFoundCase.alt.project.lift(self).map(_.bookNotFound)
    }

    def accept[A](visitor: GetBookError.Visitor[A]): A = this match {
      case value: GetBookError.BookCheckedOutCase => visitor.bookCheckedOut(value.bookCheckedOut)
      case value: GetBookError.BookNotFoundCase => visitor.bookNotFound(value.bookNotFound)
    }
  }
  object GetBookError extends ErrorSchema.Companion[GetBookError] {

    def bookCheckedOut(bookCheckedOut: BookCheckedOut): GetBookError = BookCheckedOutCase(bookCheckedOut)
    def bookNotFound(bookNotFound: BookNotFound): GetBookError = BookNotFoundCase(bookNotFound)

    val id: ShapeId = ShapeId("smithy4s.example", "GetBookError")

    val hints: Hints = Hints.empty

    final case class BookCheckedOutCase(bookCheckedOut: BookCheckedOut) extends GetBookError { final def $ordinal: Int = 0 }
    final case class BookNotFoundCase(bookNotFound: BookNotFound) extends GetBookError { final def $ordinal: Int = 1 }

    object BookCheckedOutCase {
      val hints: Hints = Hints.empty
      val schema: Schema[GetBookError.BookCheckedOutCase] = bijection(BookCheckedOut.schema.addHints(hints), GetBookError.BookCheckedOutCase(_), _.bookCheckedOut)
      val alt = schema.oneOf[GetBookError]("BookCheckedOut")
    }
    object BookNotFoundCase {
      val hints: Hints = Hints.empty
      val schema: Schema[GetBookError.BookNotFoundCase] = bijection(BookNotFound.schema.addHints(hints), GetBookError.BookNotFoundCase(_), _.bookNotFound)
      val alt = schema.oneOf[GetBookError]("BookNotFound")
    }

    trait Visitor[A] {
      def bookCheckedOut(value: BookCheckedOut): A
      def bookNotFound(value: BookNotFound): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def bookCheckedOut(value: BookCheckedOut): A = default
        def bookNotFound(value: BookNotFound): A = default
      }
    }

    implicit val schema: Schema[GetBookError] = union[GetBookError](
      GetBookError.BookCheckedOutCase.alt,
      GetBookError.BookNotFoundCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[GetBookError] = throwable match {
      case e: BookCheckedOut => Some(GetBookError.BookCheckedOutCase(e))
      case e: BookNotFound => Some(GetBookError.BookNotFoundCase(e))
      case _ => None
    }
    def unliftError(e: GetBookError): Throwable = e match {
      case GetBookError.BookCheckedOutCase(e) => e
      case GetBookError.BookNotFoundCase(e) => e
    }
  }
  final case class WhoAmI() extends LibraryServiceOperation[Unit, Nothing, WhoAmIOutput, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: LibraryServiceGen[F]): F[Unit, Nothing, WhoAmIOutput, Nothing, Nothing] = impl.whoAmI()
    def ordinal: Int = 1
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[LibraryServiceOperation,Unit, Nothing, WhoAmIOutput, Nothing, Nothing] = WhoAmI
  }
  object WhoAmI extends smithy4s.Endpoint[LibraryServiceOperation,Unit, Nothing, WhoAmIOutput, Nothing, Nothing] {
    val schema: OperationSchema[Unit, Nothing, WhoAmIOutput, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example", "WhoAmI"))
      .withInput(unit)
      .withOutput(WhoAmIOutput.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/whoami"))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): WhoAmI = WhoAmI()
  }
}

