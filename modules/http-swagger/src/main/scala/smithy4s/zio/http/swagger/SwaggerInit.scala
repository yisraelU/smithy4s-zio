package smithy4s.zio.http.swagger

private[swagger] object SwaggerInit {

  final case class SwaggerUrl(url: String, name: String)

  def javascript(urls: List[SwaggerUrl]): String = {
    val renderedUrls = urls
      .map(u => s"""{"url": "${u.url}", "name": "${u.name}"}""")
      .mkString(", ")
    s"""|window.onload = function() {
        |  window.ui = SwaggerUIBundle({
        |    urls: [$renderedUrls],
        |    dom_id: '#swagger-ui',
        |    deepLinking: true,
        |    presets: [
        |      SwaggerUIBundle.presets.apis,
        |      SwaggerUIStandalonePreset
        |    ],
        |    plugins: [
        |      SwaggerUIBundle.plugins.DownloadUrl
        |    ],
        |    layout: "StandaloneLayout"
        |  });
        |};
        |""".stripMargin
  }
}
