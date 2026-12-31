package smithy4s.zio.schema

import smithy4s.Blob
import smithy4s.time.{
  LocalDate,
  LocalTime,
  OffsetDateTime,
  Timestamp,
  ZoneOffset
}
import smithy4s.json.Json
import smithy4s.kinds.PolyFunction
import smithy4s.schema.Primitive
import zio.Chunk
import zio.schema.{Schema => ZSchema}

import scala.concurrent.duration.{Duration, FiniteDuration}
import scala.util.Try

object ZSchemaInstances {

  implicit val zBlob: ZSchema[Blob] = ZSchema
    .chunk[Byte]
    .transform(
      chunk => Blob(chunk.toArray),
      blob => Chunk.fromArray(blob.toArray)
    )

  implicit val zDocument: ZSchema[smithy4s.Document] =
    ZSchema[String].transformOrFail(
      json => Json.readDocument(json).left.map(_.getMessage),
      document => Right(Json.writeDocumentAsBlob(document).toUTF8String)
    )

  implicit val zTimestamp: ZSchema[smithy4s.time.Timestamp] =
    ZSchema[java.time.Instant].transform(
      Timestamp.fromInstant,
      _.toInstant
    )

  implicit val zLocalDate: ZSchema[LocalDate] =
    ZSchema[java.time.LocalDate].transform(LocalDate.fromJava, _.toJava)

  // LocalTime.fromJava reads only the second of the minute, so the time of day
  // is carried across as seconds and nanoseconds here
  implicit val zLocalTime: ZSchema[LocalTime] =
    ZSchema[java.time.LocalTime].transform(
      t => LocalTime(t.toSecondOfDay, t.getNano),
      t => java.time.LocalTime.ofNanoOfDay(t.toNanoOfDay)
    )

  // OffsetDateTime.timestamp holds the local date and time, not the instant
  implicit val zOffsetDateTime: ZSchema[OffsetDateTime] =
    ZSchema[java.time.OffsetDateTime].transform(
      t =>
        OffsetDateTime(
          t.toLocalDateTime.toEpochSecond(java.time.ZoneOffset.UTC),
          t.getNano,
          ZoneOffset(t.getOffset.getTotalSeconds)
        ),
      t =>
        java.time.LocalDateTime
          .ofEpochSecond(
            t.timestamp.epochSecond,
            t.timestamp.nano,
            java.time.ZoneOffset.UTC
          )
          .atOffset(java.time.ZoneOffset.ofTotalSeconds(t.offset.seconds))
    )

  // both directions go through a Long count of nanoseconds, which neither an
  // infinite Duration nor a java.time.Duration beyond ~292 years fits in
  implicit val zDuration: ZSchema[Duration] =
    ZSchema[java.time.Duration].transformOrFail(
      d =>
        Try(Duration.fromNanos(d.toNanos)).toEither.left.map(_ =>
          s"$d is out of range for a scala Duration"
        ),
      {
        case d: FiniteDuration => Right(java.time.Duration.ofNanos(d.toNanos))
        case d                 => Left(s"$d is not a finite duration")
      }
    )

  val primSchemaPf: PolyFunction[Primitive, ZSchema] =
    Primitive.deriving[ZSchema]

}
