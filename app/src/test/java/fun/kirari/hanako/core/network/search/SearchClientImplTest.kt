package `fun`.kirari.hanako.core.network.search

import `fun`.kirari.hanako.core.data.SearchProviderConfig
import `fun`.kirari.hanako.core.data.SearchProviderKind
import `fun`.kirari.hanako.core.network.NetworkClientProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchClientImplTest {

    @Test
    fun search_usesDeepSeekBearerAuthAndReturnsSourceLinks() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(
                """
                {"results":[
                  {"title":"公告","summary":"完整摘要","snippet":"短摘要","url":"https://example.com/notice"},
                  {"title":"更新","summary":"","snippet":"简述","url":"https://example.com/update"}
                ]}
                """.trimIndent()
            ))
            server.enqueue(MockResponse().setResponseCode(401))
            val client = SearchClientImpl(NetworkClientProvider())
            val provider = SearchProviderConfig(
                kind = SearchProviderKind.DEEPSEEK,
                baseUrl = server.url("/v1/tools/search").toString(),
                apiKey = "deepseek-key"
            )

            val result = client.search(provider, "发布公告", maxResults = 2, trustAllHttps = false)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v1/tools/search", request.path)
            assertEquals("Bearer deepseek-key", request.getHeader("Authorization"))
            assertEquals("""{"query":"发布公告","count":2}""", request.body.readUtf8())
            assertEquals(listOf(
                SearchHit("公告", "完整摘要", "https://example.com/notice"),
                SearchHit("更新", "简述", "https://example.com/update")
            ), result.hits)
            val failure = client.search(provider, "发布公告", maxResults = 2, trustAllHttps = false)
            assertEquals(401, failure.errorCode)
            assertTrue(failure.hits.isEmpty())
        }
    }

    @Test
    fun search_usesTavilyAdapterShape() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "results": [
                        {"title": "Tavily", "content": "Answer"}
                      ]
                    }
                    """.trimIndent()
                )
            )

            val client = SearchClientImpl(NetworkClientProvider())
            val response = client.search(
                config = SearchProviderConfig(
                    kind = SearchProviderKind.TAVILY,
                    baseUrl = server.url("/search").toString(),
                    apiKey = "key"
                ),
                query = "hanako",
                maxResults = 2
            )

            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertTrue(request.body.readUtf8().contains(""""max_results":2"""))
            assertEquals(listOf(SearchHit("Tavily", "Answer")), response.hits)
        }
    }

    @Test
    fun search_usesBraveAdapterShape() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "web": {
                        "results": [
                          {"title": "Brave", "description": "Result"}
                        ]
                      }
                    }
                    """.trimIndent()
                )
            )

            val client = SearchClientImpl(NetworkClientProvider())
            val response = client.search(
                config = SearchProviderConfig(
                    kind = SearchProviderKind.BRAVE,
                    baseUrl = server.url("/web/search").toString(),
                    apiKey = "brave-key"
                ),
                query = "latest",
                maxResults = 4
            )

            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("brave-key", request.getHeader("X-Subscription-Token"))
            assertEquals("latest", request.requestUrl?.queryParameter("q"))
            assertEquals("4", request.requestUrl?.queryParameter("count"))
            assertEquals(listOf(SearchHit("Brave", "Result")), response.hits)
        }
    }

    @Test
    fun search_usesSerperAdapterShape() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "organic": [
                        {"title": "Serper", "snippet": "Snippet"}
                      ]
                    }
                    """.trimIndent()
                )
            )

            val client = SearchClientImpl(NetworkClientProvider())
            val response = client.search(
                config = SearchProviderConfig(
                    kind = SearchProviderKind.SERPER,
                    baseUrl = server.url("/search").toString(),
                    apiKey = "serper-key"
                ),
                query = "query",
                maxResults = 1
            )

            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("serper-key", request.getHeader("X-API-KEY"))
            assertTrue(request.body.readUtf8().contains(""""q":"query""""))
            assertEquals(listOf(SearchHit("Serper", "Snippet")), response.hits)
        }
    }

    @Test
    fun search_usesCustomTavilyCompatibleAdapterShape() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "results": [
                        {"title": "Custom", "content": "Compatible"}
                      ]
                    }
                    """.trimIndent()
                )
            )

            val client = SearchClientImpl(NetworkClientProvider())
            val response = client.search(
                config = SearchProviderConfig(
                    kind = SearchProviderKind.CUSTOM,
                    baseUrl = server.url("/custom").toString(),
                    apiKey = "custom-key"
                ),
                query = "query",
                maxResults = 3
            )

            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals(listOf(SearchHit("Custom", "Compatible")), response.hits)
        }
    }
}
