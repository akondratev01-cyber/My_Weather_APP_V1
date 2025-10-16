package com.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.util.concurrent.CompletableFuture;

// Реализуем логику взаимодействия с API Яндекс.Погоды
public class WeatherClient {
    private static final String API_URL = "https://api.weather.yandex.ru/v2/forecast";
    private final String apiKey;
    private final ObjectMapper objectMapper = new ObjectMapper(); // Инструмент Jackson для парсинга JSON

    // Создаем конструктор, который принимает API-ключ и будет использоваться для всех запросов (обеспечиваем безопасность, не храним ключ в коде)
    public WeatherClient(String apiKey) {
        this.apiKey = apiKey;
    }


    // Получаем прогноз погоды для указанных координат
    public JsonNode getWeatherForecast(double lat, double lon, int limit) {
        // Создаем HTTP-клиент
        HttpClient client = HttpClient.newHttpClient();

        // Формируем запрос
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL + "?lat=" + lat + "&lon=" + lon + "&limit=" + limit))
                .header("X-Yandex-Weather-Key", apiKey)
                .GET()
                .build();

        // Асинхронный запрос
        CompletableFuture<HttpResponse<String>> responseFuture =
                client.sendAsync(request, HttpResponse.BodyHandlers.ofString());

        HttpResponse<String> response = responseFuture.join(); // Блокировка потока

        // Проверка статус-кода
        if (response.statusCode() != 200) {
            throw new RuntimeException("Ошибка API: HTTP " + response.statusCode());
        }

        // Обработка ошибок парсинга JSON
        try {
            return objectMapper.readTree(response.body());
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Ошибка парсинга JSON от API: " + e.getMessage(), e);
        }
    }

    // Вычисляем среднюю температуру за заданный период времени
    public double calculateAverageTemp(JsonNode response, int days) {
        // Проверяем наличие поля forecasts
        if (!response.has("forecasts")) {
            throw new IllegalArgumentException("Поле 'forecasts' отсутствует в ответе API Яндекс.Погода");
        }

        JsonNode forecasts = response.get("forecasts");

        // Проверка количества дней
        if (forecasts.size() < days) {
            throw new IllegalArgumentException(
                    "Количество доступных прогнозов (" + forecasts.size() +
                            ") меньше запрашиваемого периода (" + days + ")"
            );
        }

        double sum = 0;

        for (int i = 0; i < days; i++) {
            JsonNode day = forecasts.get(i);
            if (day == null) {
                throw new IllegalArgumentException("Прогноз для дня " + (i + 1) + " отсутствует (null)");
            }

            // Проверка вложенных полей
            JsonNode parts = day.path("parts");
            if (!parts.isContainerNode()) {
                throw new IllegalArgumentException("Раздел 'parts' не найден для дня " + (i + 1));
            }

            JsonNode dayPart = parts.path("day");
            if (!dayPart.isContainerNode()) {
                throw new IllegalArgumentException("Раздел 'day' не найден для дня " + (i + 1));
            }

            if (!dayPart.has("temp_avg")) {
                throw new IllegalArgumentException("Поле 'temp_avg' отсутствует для дня " + (i + 1));
            }

            sum += dayPart.get("temp_avg").asDouble();
        }

        // Реализация округления до одного знака
        return Math.round(sum / days * 10.0) / 10.0;
    }
}