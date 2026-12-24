package smithy4s.zio.http

import smithy4s.http.CaseInsensitive
import smithy4s.zio.http.internal.{
  fromSmithy4sHttpResponse,
  toSmithy4sHttpResponse
}
import smithy4s.Blob
import smithy4s.http.{HttpResponse => Smithy4sHttpResponse}
import zio.Scope
import zio.http.{Header, Headers, Response, Status}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}

object InternalConversionsSpec extends ZIOSpecDefault {

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("request and response conversions")(
      test("repeated response headers keep all their values") {
        val response = Response(
          Status.Ok,
          Headers(
            Header.Custom("X-Item", "a"),
            Header.Custom("X-Item", "b")
          )
        )
        toSmithy4sHttpResponse(response).map { converted =>
          assertTrue(
            converted.headers.get(CaseInsensitive("x-item")) ==
              Some(List("a", "b"))
          )
        }
      },
      test("a body is sent with a known length") {
        val response = fromSmithy4sHttpResponse(
          Smithy4sHttpResponse(200, Map.empty, Blob("hello"))
        )
        assertTrue(response.body.knownContentLength == Some(5L))
      },
      test("status codes outside the registered set are allowed") {
        val response = fromSmithy4sHttpResponse(
          Smithy4sHttpResponse(299, Map.empty, Blob.empty)
        )
        assertTrue(response.status.code == 299)
      }
    )
}
