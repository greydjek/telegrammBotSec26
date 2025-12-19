package sec26.bot.telegrammbotsec26;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.HashMap;
import java.util.Map;

@Component
public class SimpleTelegramBot extends TelegramLongPollingBot {

    @Value("${telegram.bot.token}")
    private String botToken;

    @Value("${telegram.bot.username}")
    private String botUsername;

    @Autowired
    private ApiService apiService;

    // Храним состояния пользователей: chatId -> состояние
    private final Map<Long, UserState> userStates = new HashMap<>();

    // Храним временные данные пользователей: chatId -> данные
    private final Map<Long, String> userData = new HashMap<>();

    enum UserState {
        WAITING_FOR_SEARCH_NAME,
        WAITING_FOR_PAGE_NUMBER,
        NONE
    }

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
            String user = update.getMessage().getFrom().getUserName();

            System.out.println("📨 Сообщение от @" + user + ": " + messageText);

            // Проверяем состояние пользователя
            UserState currentState = userStates.getOrDefault(chatId, UserState.NONE);

            if (currentState == UserState.WAITING_FOR_SEARCH_NAME) {
                // Пользователь ввел имя для поиска
                handleSearchInput(chatId, messageText);
                userStates.put(chatId, UserState.NONE);
            } else if (currentState == UserState.WAITING_FOR_PAGE_NUMBER) {
                // Пользователь ввел номер страницы
                handlePageInput(chatId, messageText);
                userStates.put(chatId, UserState.NONE);
            } else {
                // Обработка команд
                handleCommand(chatId, messageText);
            }
        }
    }

    private void handleCommand(long chatId, String command) {
        String response;

        switch (command) {
            case "/start":
                response = "👋 *Добро пожаловать в бот поиска студентов!*\n\n" +
                           "🔍 *Доступные команды:*\n" +
                           "/find - поиск студента по имени\n" +
                           "/findpage - поиск с пагинацией\n" +
                           "/all - все студенты\n" +
                           "/help - помощь\n\n" +
                           "💡 *Примеры:*\n" +
                           "• `/find` → введите имя\n" +
                           "• `/findpage иван 2` → поиск \"иван\" на 2 странице";
                sendMessage(chatId, response, true);
                break;

            case "/find":
                // Устанавливаем состояние ожидания имени
                userStates.put(chatId, UserState.WAITING_FOR_SEARCH_NAME);
                response = "🔍 *Поиск студента*\n\n" +
                           "Введите имя или фамилию студента:";
                sendMessage(chatId, response, true);
                break;

            case "/findpage":
                response = "🔢 *Поиск с пагинацией*\n\n" +
                           "Введите команду в формате:\n" +
                           "`/findpage имя страница`\n\n" +
                           "*Примеры:*\n" +
                           "• `/findpage иван 1`\n" +
                           "• `/findpage петров 2`";
                sendMessage(chatId, response, true);
                break;

            case "/all":
                response = "⏳ Запрашиваю список всех студентов...";
                sendMessage(chatId, response, false);

                // Отправляем запрос к API
                String apiResponse = apiService.fetchData("/student");
                sendFormattedMessage(chatId, "📚 *Список студентов:*\n\n" + apiResponse);
                break;

            case "/help":
                response = "📋 *Доступные команды:*\n\n" +
                           "/start - Начать работу\n" +
                           "/find - Поиск студента по имени\n" +
                           "/findpage - Поиск с указанием страницы\n" +
                           "/all - Список всех студентов\n" +
                           "/help - Эта справка\n\n" +
                           "🔍 *Как искать:*\n" +
                           "1. Отправьте `/find`\n" +
                           "2. Введите имя студента\n" +
                           "3. Получите результаты\n\n" +
                           "📄 *Поиск с пагинацией:*\n" +
                           "Используйте `/findpage имя страница`\n" +
                           "Например: `/findpage иван 2`";
                sendMessage(chatId, response, true);
                break;

            default:
                // Проверяем, не команда ли это с параметрами
                if (command.startsWith("/findpage ")) {
                    handleFindPageCommand(chatId, command);
                } else {
                    response = "❌ Неизвестная команда. Используйте /help для списка команд.";
                    sendMessage(chatId, response, false);
                }
                break;
        }
    }

    private void handleSearchInput(long chatId, String searchTerm) {
        if (searchTerm == null || searchTerm.trim().isEmpty()) {
            sendMessage(chatId, "❌ Имя не может быть пустым. Попробуйте снова: /find", false);
            return;
        }

        // Уведомление о начале поиска
        sendMessage(chatId, "🔎 Ищу студентов с именем: *" + searchTerm.trim() + "*", true);

        try {
            // Отправляем запрос к API
            String searchResult = apiService.searchStudentsByName(searchTerm.trim());
            sendFormattedMessage(chatId, searchResult);

            // Предлагаем следующие действия
            if (!searchResult.startsWith("❌")) {
                sendMessage(chatId,
                        "💡 *Что дальше?*\n" +
                        "• Для нового поиска отправьте `/find`\n" +
                        "• Для просмотра всех студентов отправьте `/all`",
                        true);
            }

        } catch (Exception e) {
            sendMessage(chatId, "❌ Ошибка при поиске: " + e.getMessage(), false);
        }
    }

    private void handleFindPageCommand(long chatId, String command) {
        // Формат: /findpage имя страница
        String[] parts = command.split(" ", 3);

        if (parts.length < 3) {
            sendMessage(chatId, "❌ Неправильный формат. Используйте: `/findpage имя страница`", true);
            return;
        }

        String name = parts[1];
        String pageStr = parts[2];

        try {
            int page = Integer.parseInt(pageStr);
            if (page < 1) {
                sendMessage(chatId, "❌ Номер страницы должен быть положительным числом", false);
                return;
            }

            sendMessage(chatId, "🔍 Ищу \"" + name + "\" на странице " + page + "...", false);

            // Здесь можно добавить пагинацию в API запрос
            // Пока просто ищем по имени
            String searchResult = apiService.searchStudentsByName(name);

            // Добавляем информацию о странице
            if (!searchResult.startsWith("❌")) {
                searchResult = "📄 *Страница " + page + "*\n\n" + searchResult;
            }

            sendFormattedMessage(chatId, searchResult);

        } catch (NumberFormatException e) {
            sendMessage(chatId, "❌ Номер страницы должен быть числом", false);
        } catch (Exception e) {
            sendMessage(chatId, "❌ Ошибка при поиске: " + e.getMessage(), false);
        }
    }

    private void handlePageInput(long chatId, String pageInput) {
        // Обработка ввода номера страницы (если реализуете более сложную пагинацию)
        sendMessage(chatId, "Функционал расширенной пагинации в разработке", false);
    }

    /**
     * Отправляет сообщение с автоматическим определением формата
     */
    private void sendFormattedMessage(long chatId, String text) {
        // Проверяем, содержит ли текст Markdown-символы
        boolean hasMarkdown = text.contains("*") || text.contains("_") || text.contains("`") ||
                              text.contains("[") || text.contains("]");

        // Проверяем, является ли это ошибкой
        boolean isError = text.startsWith("❌") || text.startsWith("⚠️") ||
                          text.contains("Ошибка") || text.contains("ошибка");

        // Для ошибок отключаем Markdown
        if (isError) {
            sendMessage(chatId, text, false);
        } else {
            sendMessage(chatId, text, hasMarkdown);
        }
    }

    /**
     * Отправка сообщения с возможностью выбора формата
     */
    private void sendMessage(long chatId, String text, boolean useMarkdown) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(text);

        if (useMarkdown) {
            message.enableMarkdown(true);
            message.setParseMode("Markdown");
        }

        try {
            execute(message);
        } catch (TelegramApiException e) {
            System.err.println("Ошибка отправки сообщения: " + e.getMessage());

            // Пробуем отправить без разметки
            if (e.getMessage().contains("can't parse entities")) {
                try {
                    message.setParseMode(null);
                    message.enableMarkdown(false);
                    execute(message);
                } catch (TelegramApiException e2) {
                    System.err.println("Повторная ошибка отправки: " + e2.getMessage());
                }
            }
        }
    }
}