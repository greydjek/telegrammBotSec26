package sec26.bot.telegrammbotsec26;
import org.apache.http.client.CookieStore;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.BasicCookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ApacheHTTPService {

    private CloseableHttpClient httpClient;
    private CookieStore cookieStore;

    public ApacheHTTPService() {
        this.cookieStore = new BasicCookieStore();
        this.httpClient = HttpClients.custom()
                .setDefaultCookieStore(cookieStore)
                .build();
    }

    /**
     * Авторизация через форму входа
     */
    public boolean login(String loginUrl, String username, String password) {
        try {
            HttpPost post = new HttpPost(loginUrl);

            // Формируем параметры формы
            List<NameValuePair> params = new ArrayList<>();
            params.add(new BasicNameValuePair("username", username));
            params.add(new BasicNameValuePair("password", password));
            post.setEntity(new UrlEncodedFormEntity(params));

            try (CloseableHttpResponse response = httpClient.execute(post)) {
                int statusCode = response.getStatusLine().getStatusCode();
                System.out.println("Статус авторизации: " + statusCode);

                // Проверяем успешность авторизации
                if (statusCode == 200 || statusCode == 302) {
                    System.out.println("✅ Авторизация успешна");
                    System.out.println("🍪 Cookies сохранены: " + cookieStore.getCookies().size());
                    return true;
                }
            }
        } catch (Exception e) {
            System.err.println("❌ Ошибка авторизации: " + e.getMessage());
        }
        return false;
    }

    /**
     * Получение данных с авторизованной сессией
     */
    public String fetchData(String url) {
        try {
            HttpGet get = new HttpGet(url);

            try (CloseableHttpResponse response = httpClient.execute(get)) {
                String content = EntityUtils.toString(response.getEntity());
                int statusCode = response.getStatusLine().getStatusCode();

                if (statusCode == 200) {
                    return content;
                } else {
                    return "❌ HTTP ошибка: " + statusCode;
                }
            }
        } catch (Exception e) {
            return "⚠️ Ошибка запроса: " + e.getMessage();
        }
    }
}