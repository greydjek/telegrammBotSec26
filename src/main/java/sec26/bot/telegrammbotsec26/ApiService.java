package sec26.bot.telegrammbotsec26;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

@Service
public class ApiService {

    private final RestTemplate restTemplate;
    private final String apiBaseUrl;
    private final String username;
    private final String password;

    // Храним сессионные cookies
    private String sessionCookie = null;

    public ApiService(RestTemplate restTemplate,
                      @Value("${remote.api.url}") String apiBaseUrl,
                      @Value("${remote.api.username}") String username,
                      @Value("${remote.api.password}") String password) {
        this.restTemplate = restTemplate;
        this.apiBaseUrl = apiBaseUrl;
        this.username = username;
        this.password = password;
    }

    /**
     * Аутентификация на сервере и получение сессии
     */
    private boolean authenticate() {
        try {
            // Формируем данные для входа (form data)
            MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
            formData.add("username", username);
            formData.add("password", password);

            // Заголовки для form-based authentication
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            HttpEntity<MultiValueMap<String, String>> request =
                    new HttpEntity<>(formData, headers);

            // Отправляем POST на endpoint аутентификации (часто /login или /j_spring_security_check)
            ResponseEntity<String> response = restTemplate.postForEntity(
                    apiBaseUrl + "/login",
                    request,
                    String.class
            );

            if (response.getHeaders().get("Set-Cookie") != null) {
                // Получаем все cookies
                List<String> cookies = response.getHeaders().get("Set-Cookie");
                if (cookies != null && !cookies.isEmpty()) {
                    sessionCookie = cookies.get(0);
                    System.out.println("✅ Аутентификация успешна, получена сессия: " + sessionCookie);
                }
            }
            return true;
        } catch (Exception e) {
            System.err.println("❌ Ошибка аутентификации: " + e.getMessage());
            sessionCookie = null;
            return false;
        }
    }

    /**
     * Получает данные с защищенного API
     */
    public String fetchData(String endpoint) {
        try {
            // Если нет сессии, проходим аутентификацию
            if (sessionCookie == null) {
                authenticate();
            }

            // Формируем запрос с session cookie
            HttpHeaders headers = new HttpHeaders();
            headers.set("Cookie", sessionCookie);
            headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));

            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    apiBaseUrl + endpoint,
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            if (response.getStatusCode() == HttpStatus.OK) {
                return formatResponse(response.getBody());
            } else if (response.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                // Сессия истекла, пробуем заново
                authenticate();
                return fetchData(endpoint); // Рекурсивный вызов
            } else {
                return "❌ Ошибка сервера: " + response.getStatusCode();
            }

        } catch (HttpClientErrorException.Unauthorized e) {
            return "❌ Не авторизован. Проверьте логин и пароль в application.properties";
        } catch (Exception e) {
            e.printStackTrace();
            return "⚠️ Ошибка соединения: " + e.getMessage();
        }
    }

    private String formatResponse(String body) {
        // Обработка ответа
        if (body != null && body.contains("<html>")) {
            // Сервер вернул HTML вместо JSON
            return "⚠️ Сервер вернул HTML (возможно, форма входа). Проверьте аутентификацию.";
        }

        // Форматирование JSON для отображения
        try {
            // ... ваш код форматирования
            return "✅ Данные получены:\n" + body;
        } catch (Exception e) {
            return "📄 Ответ сервера:\n" + body;
        }
    }

    public String searchStudentsByName(String name) {
        try {
            // Если нет сессии, проходим аутентификацию
            if (sessionCookie == null) {
                if (!authenticate()) {
                    return "❌ Ошибка авторизации на сервере";
                }
            }

            // Формируем запрос с cookie
            HttpHeaders headers = new HttpHeaders();
            headers.add("Cookie", sessionCookie);
            headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));

            // Кодируем имя для URL (важно!)
            String encodedName = URLEncoder.encode(name, StandardCharsets.UTF_8.toString());
            String url = apiBaseUrl + "/student/find_like?likeName=" + encodedName;

            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    entity,
                    String.class
            );

            if (response.getStatusCode() == HttpStatus.OK) {
                return formatSearchResults(response.getBody(), name);
            } else if (response.getStatusCode() == HttpStatus.NOT_FOUND) {
                return "❌ Студенты с именем \"" + name + "\" не найдены";
            } else {
                return "❌ Ошибка сервера: " + response.getStatusCode();
            }

        } catch (HttpClientErrorException.Unauthorized e) {
            // Пробуем переаутентифицироваться
            sessionCookie = null;
            return searchStudentsByName(name);

        } catch (Exception e) {
            e.printStackTrace();
            return "⚠️ Ошибка при поиске: " + e.getMessage();
        }
    }

    /**
     * Форматирование результатов поиска для Telegram
     */
    private String formatSearchResults(String jsonResponse, String searchTerm) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode students = mapper.readTree(jsonResponse);

            if (students.isEmpty()) {
                return "❌ Студенты с именем \"" + escapeMarkdown(searchTerm) + "\" не найдены";
            }

            StringBuilder sb = new StringBuilder();
            sb.append("🔍 *Результаты поиска* (\"").append(escapeMarkdown(searchTerm)).append("\")\n\n");

            int count = 1;
            for (JsonNode student : students) {
                sb.append(count++).append(". ");

                // Извлекаем данные студента (адаптируйте под вашу структуру)
                if (student.has("firstName") && student.has("lastName")) {
                    sb.append(escapeMarkdown(student.get("firstName").asText()))
                            .append(" ")
                            .append(escapeMarkdown(student.get("lastName").asText()));
                } else if (student.has("name")) {
                    sb.append(escapeMarkdown(student.get("name").asText()));
                }

                if (student.has("email")) {
                    sb.append("\n   📧 ").append(student.get("email").asText());
                }

                if (student.has("id")) {
                    sb.append("\n   🆔 ID: ").append(student.get("id").asText());
                }

                if (student.has("createdAt")) {
                    try {
                        LocalDateTime date = LocalDateTime.parse(
                                student.get("createdAt").asText(),
                                DateTimeFormatter.ISO_DATE_TIME
                        );
                        sb.append("\n   📅 ").append(date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")));
                    } catch (Exception e) {
                        // Если не удалось распарсить дату
                        sb.append("\n   📅 ").append(student.get("createdAt").asText());
                    }
                }

                sb.append("\n\n");

                // Ограничиваем вывод
                if (count > 10) {
                    sb.append("... и еще ").append(students.size() - 10).append(" результатов");
                    break;
                }
            }

            return sb.toString();

        } catch (Exception e) {
            // Если не удалось распарсить JSON, возвращаем как есть
            System.err.println("Ошибка парсинга JSON: " + e.getMessage());
            return "📄 *Результаты поиска:*\n```json\n" +
                   jsonResponse.substring(0, Math.min(2000, jsonResponse.length())) +
                   "\n```";
        }
    }

    private String escapeMarkdown(String text) {
        if (text == null) return "";
        String[] specialChars = {"*", "_", "[", "]", "(", ")", "~", "`", ">", "#", "+", "-", "=", "|", "{", "}", ".", "!"};
        for (String ch : specialChars) {
            text = text.replace(ch, "\\" + ch);
        }
        return text;
    }
}