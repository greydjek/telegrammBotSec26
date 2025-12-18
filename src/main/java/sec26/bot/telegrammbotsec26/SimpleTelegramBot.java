package sec26.bot.telegrammbotsec26;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

@Component
public class SimpleTelegramBot extends TelegramLongPollingBot {

    private static final Logger log = LoggerFactory.getLogger(SimpleTelegramBot.class);

    @Value("${telegram.bot.token}")
    private String botToken;

    @Value("${telegram.bot.username}")
    private String botUsername;

    @Value("${remote.api.url}")
    private String apiUrl;

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public String getBotToken() {
        return botToken;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasMessage() && update.getMessage().hasText()) {
            String messageText = update.getMessage().getText();
            long chatId = update.getMessage().getChatId();

            switch (messageText) {
                case "/start":
                    sendMessage(chatId, "Привет! Я бот для получения данных с сервера.\n" +
                                        "Доступные команды:\n" +
                                        "/posts - получить список постов\n" +
                                        "/users - получить список пользователей\n" +
                                        "/help - помощь");
                    log.info("***command start complete***");
                    break;

                case "/posts":
                    String posts = fetchDataFromAPI("/posts");
                    sendMessage(chatId, posts);
                    break;

                case "/users":
                    String users = fetchDataFromAPI("/users");
                    sendMessage(chatId, users);
                    break;

                case "/help":
                    sendMessage(chatId, "Просто отправь команду:\n" +
                                        "/posts - получить посты\n" +
                                        "/users - получить пользователей");
                    break;

                default:
                    sendMessage(chatId, "Неизвестная команда. Используй /help для списка команд.");
            }
        }
    }

    /**
     * Метод для получения данных с удаленного сервера
     */
    private String fetchDataFromAPI(String endpoint) {
        StringBuilder response = new StringBuilder();

        try {
            URL url = new URL(apiUrl + endpoint);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);

            int responseCode = connection.getResponseCode();

            if (responseCode == HttpURLConnection.HTTP_OK) {
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(connection.getInputStream()));
                String inputLine;

                while ((inputLine = in.readLine()) != null) {
                    response.append(inputLine);
                }
                in.close();

                // Форматируем JSON для читаемости
                return formatJsonResponse(response.toString());
            } else {
                return "Ошибка при запросе к серверу: " + responseCode;
            }

        } catch (Exception e) {
            e.printStackTrace();
            return "Произошла ошибка: " + e.getMessage();
        }
    }

    /**
     * Упрощенное форматирование JSON для Telegram
     */
    private String formatJsonResponse(String json) {
        // Для простоты ограничим вывод
        if (json.length() > 3000) {
            json = json.substring(0, 3000) + "...\n[Данные обрезаны, слишком большой ответ]";
        }

        // Заменяем специальные символы для лучшей читаемости
        json = json.replace("{", "\n{")
                .replace("},", "},\n")
                .replace("[", "[\n")
                .replace("]", "\n]");

        return "Данные с сервера:\n" + json;
    }

    /**
     * Отправка сообщения в Telegram
     */
    private void sendMessage(long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(text);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }
}
