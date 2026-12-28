package smithy4s.zio.http.internal

import smithy4s.client.UnaryLowLevelClient
import zio.http.{Client, Request, Response}
import zio.Task

private[http] object ZHttpToSmithy4sClient {

  def apply(
      client: Client
  ): UnaryLowLevelClient[Task, Request, Response] = {
    new UnaryLowLevelClient[Task, Request, Response] {
      def run[Output](request: Request)(
          cb: Response => Task[Output]
      ): Task[Output] =
        // The callback decodes the whole body, so the response is read
        // in full and its connection released before the callback runs.
        client.batched(request).flatMap(cb)
    }
  }
}
