package smithy4s.zio.schema

import smithy4s.schema._
import smithy4s.{Schema, _}
import _root_.zio.schema.{CaseSet, Schema => ZSchema}
import _root_.zio.Chunk
import scala.collection.immutable.ListMap

object SchemaVisitorZSchemaGen extends CachedSchemaCompiler.Impl[ZSchema] {

  protected type Aux[A] = ZSchema[A]

  def fromSchema[A](
      schema: Schema[A],
      cache: Cache
  ): ZSchema[A] = {
    schema.compile(new SchemaVisitorZSchemaGen(cache))
  }

}

final class SchemaVisitorZSchemaGen(
    val cache: CompilationCache[ZSchema]
) extends SchemaVisitor.Cached[ZSchema] {
  self =>

  override def primitive[P](
      shapeId: ShapeId,
      hints: Hints,
      tag: Primitive[P]
  ): ZSchema[P] = {
    ZSchemaInstances.primSchemaPf(tag)
  }

  override def collection[C[_], A](
      shapeId: ShapeId,
      hints: Hints,
      tag: CollectionTag[C],
      member: Schema[A]
  ): ZSchema[C[A]] = {
    // Compile member schema ONCE, not on every collection access
    implicit val memberSchema: ZSchema[A] = member.compile(self)
    tag match {
      case CollectionTag.ListTag       => ZSchema.list[A]
      case CollectionTag.SetTag        => ZSchema.set[A]
      case CollectionTag.VectorTag     => ZSchema.vector[A]
      case CollectionTag.IndexedSeqTag =>
        ZSchema.vector[A].transform(_.toIndexedSeq, _.toVector)
    }
  }

  override def map[C[_, _], K, V](
      shapeId: ShapeId,
      hints: Hints,
      tag: MapTag[C],
      key: Schema[K],
      value: Schema[V]
  ): ZSchema[C[K, V]] = {
    // Compile key and value schemas ONCE, not on every map access
    implicit val keySchema: ZSchema[K] = key.compile(self)
    implicit val valueSchema: ZSchema[V] = value.compile(self)
    ZSchema.map[K, V].transform(tag.fromScalaMap(_), tag.toScalaMap(_))
  }

  override def enumeration[E](
      shapeId: ShapeId,
      hints: Hints,
      tag: EnumTag[E],
      values: List[EnumValue[E]]
  ): ZSchema[E] = {
    // For enumerations, we map to String or Int schema and transform
    tag match {
      case EnumTag.IntEnum(value, unknown) =>
        ZSchema[Int].transformOrFail(
          (i: Int) =>
            values
              .find(_.intValue == i)
              .map(_.value)
              .orElse(unknown.map(_(i)))
              .toRight(s"Unknown enum value: $i"),
          (e: E) => Right(value(e))
        )
      case EnumTag.StringEnum(value, unknown) =>
        ZSchema[String].transformOrFail(
          (s: String) =>
            values
              .find(_.stringValue == s)
              .map(_.value)
              .orElse(unknown.map(_(s)))
              .toRight(s"Unknown enum value: $s"),
          (e: E) => Right(value(e))
        )
    }
  }

  override def struct[S](
      shapeId: ShapeId,
      hints: Hints,
      fields: Vector[Field[S, ?]],
      make: IndexedSeq[Any] => S
  ): ZSchema[S] = {
    // We use GenericRecord (runtime-dynamic) and transform to the target type S
    // This allows smithy4s-generated types to access ZIO Schema's ecosystem
    // (codecs, validation, migrations, etc.)

    val typeId = _root_.zio.schema.TypeId.parse(shapeId.toString)

    // IMPORTANT: Compile all field schemas ONCE upfront, not on every field access
    val zFields: Seq[_root_.zio.schema.Schema.Field[ListMap[String, ?], Any]] =
      fields.map { field =>
        val fieldSchema: ZSchema[Any] =
          field.schema.compile(self).asInstanceOf[ZSchema[Any]]
        _root_.zio.schema.Schema.Field(
          name0 = field.label,
          schema0 = fieldSchema,
          annotations0 = Chunk.empty,
          validation0 = _root_.zio.schema.validation.Validation.succeed,
          get0 = (m: ListMap[String, ?]) => m(field.label),
          set0 = (m: ListMap[String, ?], a: Any) => m.updated(field.label, a)
        )
      }

    // Create the GenericRecord schema
    val recordSchema: ZSchema[ListMap[String, ?]] =
      _root_.zio.schema.Schema.record(typeId, zFields*)

    // Transform from ListMap[String, ?] to S
    recordSchema.transform(
      // Decode: ListMap[String, ?] => S
      // This lambda IS on the hot path, but only accesses pre-computed data
      (m: ListMap[String, ?]) => {
        val fieldValues = fields.map(f => m(f.label))
        make(fieldValues)
      },
      // Encode: S => ListMap[String, ?]
      // This lambda IS on the hot path, but only accesses pre-computed data
      (s: S) => {
        val entries = fields.map(f => f.label -> f.get(s))
        ListMap(entries*)
      }
    )
  }

  override def union[U](
      shapeId: ShapeId,
      hints: Hints,
      alternatives: Vector[Alt[U, ?]],
      dispatch: Alt.Dispatcher[U]
  ): ZSchema[U] = {
    // Each alternative becomes a case of a ZIO Schema enum, named after the
    // alternative's label, so codecs see the union as a sum type.
    //
    // ZIO Schema codecs treat a decoded case value as a value of the enum,
    // which holds for sealed-trait subtypes but not for an alternative
    // wrapping another type. Each case therefore carries a schema of `U`
    // itself, restricted to that alternative.
    def toCase[A](alt: Alt[U, A]): ZSchema.Case[U, U] =
      ZSchema.Case[U, U](
        id = alt.label,
        schema = alt.schema
          .compile(self)
          .transform[U](alt.inject, (u: U) => alt.project(u)),
        unsafeDeconstruct = identity,
        construct = identity,
        isCase = alt.project.isDefinedAt
      )

    val cases = alternatives.map(alt => toCase(alt))
    ZSchema.enumeration[U, CaseSet.Aux[U]](
      _root_.zio.schema.TypeId.parse(shapeId.toString),
      CaseSet(cases: _*).asInstanceOf[CaseSet.Aux[U]]
    )
  }

  override def biject[A, B](
      schema: Schema[A],
      bijection: Bijection[A, B]
  ): ZSchema[B] = {
    // Compile schema ONCE, not on every bijection access
    val memberSchema: ZSchema[A] = schema.compile(self)
    memberSchema.transform(bijection.to, bijection.from)
  }

  override def refine[A, B](
      schema: Schema[A],
      refinement: Refinement[A, B]
  ): ZSchema[B] = {
    // Compile schema ONCE, not on every refinement access
    val memberSchema: ZSchema[A] = schema.compile(self)
    memberSchema.transformOrFail(
      refinement.apply,
      b => Right(refinement.from(b))
    )
  }

  override def lazily[A](suspend: Lazy[Schema[A]]): ZSchema[A] = {
    // Lazy compilation - deferred but still compiled only once when accessed
    val zschema: Lazy[ZSchema[A]] = suspend.map(self(_))
    ZSchema.defer(zschema.value)
  }

  override def option[C[_], A](
      tag: OptionalTag[C],
      schema: Schema[A]
  ): ZSchema[C[A]] = {
    // Compile schema ONCE, not on every option access
    implicit val memberSchema: ZSchema[A] = schema.compile(self)
    ZSchema
      .option[A]
      .transform(tag.fromScalaOption(_), tag.toScalaOption(_))
  }
}
