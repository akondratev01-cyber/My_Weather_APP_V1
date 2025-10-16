package com.example;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Scanner;
import java.util.logging.Logger;
import java.util.logging.Level;

// Точка входа в приложение, реализующее консольный клиент для получения метаданных с API Яндекс.Погоды.
public class WeatherApp {
    private static final Logger LOGGER = Logger.getLogger(WeatherApp.class.getName());

    // Задаем константы для корректного ввода входных параметров от пользователя
    private static final double MIN_LAT = -90.0;
    private static final double MAX_LAT = 90.0;
    private static final double MIN_LON = -180.0;
    private static final double MAX_LON = 180.0;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 7; // максимальный лимит дней для запроса

    public static void main(String[] args) {
        // Реализуем сканер для чтения ввода из консоли
        try (Scanner scanner = new Scanner(System.in)) {
            double lat = readCoordinate(scanner, "широту (lat)", MIN_LAT, MAX_LAT); // запрашиваем у пользователя широту
            double lon = readCoordinate(scanner, "долготу (lon)", MIN_LON, MAX_LON); // запрашиваем у пользователя долготу
            int limit = readInteger(scanner, "количество дней прогноза (limit)", MIN_LIMIT, MAX_LIMIT); // запрашиваем у пользователя за какое количество дней необходимо вывести информацию о прогнозе температуры
            String apiKey = System.getenv("WEATHER_API_KEY"); // запрашиваем из переменной окружения API-ключ
            if (apiKey == null || apiKey.isEmpty()) {
                apiKey = "29dd63c5-c56e-433c-83d5-a19267b2e652"; // если API-ключ не найден, используем тестовый бесплатный ключ выданный на 7 дней
            }

            // Создаем клиент WeatherClient и отправляем запрос к API
            WeatherClient client = new WeatherClient(apiKey);
            JsonNode response = client.getWeatherForecast(lat, lon, limit);
            printResponse(response, lat, lon, limit, client); // выводим ответ API и расчитанные температуры

            // Обрабатываем исключения
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Неожиданная ошибка", e);
            e.printStackTrace();
        }
        // закрываем сканер
    }
    // Реализуем ввод координат с поддержкой знаков "точка" и "запятая", так же проверяем не ввел ли пользователь пустую строку (защита от случайного нажатия "Enter" при вводе параметров)
    private static double readCoordinate(Scanner scanner, String name, double min, double max) {
        while (true) {
            System.out.print("Введите " + name + " (" + min + " до " + max + "): ");
            String input = scanner.nextLine().trim();

            if (input.isEmpty()) {
                System.err.println("Ошибка: поле не может быть пустым. Попробуйте ещё раз.");
                continue;
            }

            try {
                double value = parseDouble(input);
                if (value < min || value > max) {
                    System.err.println("Ошибка: " + name + " должна быть от " + min + " до " + max + ". Попробуйте ещё раз.");
                    continue;
                }
                return value;
            } catch (IllegalArgumentException e) {
                System.err.println("Ошибка: введите число (допустимы цифры, точка или запятая). Пример: 55.75 или 55,75");
            }
        }
    }

    // Реализуем ввод целочисленных значений для диапазона дней прогноза, с защитой от ввода пустой строки (например случайное нажатие клавиши "Enter")
    private static int readInteger(Scanner scanner, String name, int min, int max) {
        while (true) {
            System.out.print("Введите " + name + " (" + min + "-" + max + "): ");
            String input = scanner.nextLine().trim();

            if (input.isEmpty()) {
                System.err.println("Ошибка: поле не может быть пустым. Попробуйте ещё раз.");
                continue;
            }

            // проверяем что бы входные параметры входили в диапозон чисел от минимального до максимального числа
            try {
                int value = Integer.parseInt(input);
                if (value < min || value > max) {
                    System.err.println("Ошибка: " + name + " должно быть от " + min + " до " + max + ". Попробуйте ещё раз.");
                    continue;
                }
                return value;
            } catch (NumberFormatException e) {
                System.err.println("Ошибка: введите целое число от " + min + " до " + max + ".");
            }
        }
    }

    // Проверяем, что ответ от API не null и выводим полный JSON-ответ в формате toPrettyString()
    private static void printResponse(JsonNode response, double lat, double lon, int limit, WeatherClient client) {
        if (response == null) {
            System.err.println("Ошибка: получен пустой ответ от API");
            return;
        }

        System.out.println("\nОтвет от Яндекс-сервиса:");
        System.out.println(response.toPrettyString());
        System.out.printf("Координаты: широта = %.6f, долгота = %.6f%n", lat, lon); // печатаем координаты, указанные пользователем

        // Извлекаем и выводим информацию о часовом поясе (например, "Europe/Moscow")
        JsonNode tzNameNode = response.path("info").path("tzinfo").path("name");
        if (tzNameNode.isValueNode() && !tzNameNode.isNull()) {
            String timezoneName = tzNameNode.asText();
            System.out.println("Часовой пояс: " + timezoneName);
        } else {
            System.out.println("Часовой пояс: не найден в ответе API");
        }

        // Проверка текущей температуры и вывод информации в консоль
        JsonNode tempNode = response.path("fact").path("temp");
        // Реализуем защиту от ошибок, предотвращаем падение программы при отсутствии обрабатываемого поля
        if (tempNode.isValueNode() && tempNode.canConvertToInt()) {
            int currentTemp = tempNode.asInt();
            System.out.println("\nТекущая температура: " + currentTemp + "°C");
        } else {
            System.out.println("\nТекущая температура: не найдена или некорректна в ответе API");
        }

        // Выводим информацию о средней температуре в консоль
        try {
            double avgTemp = client.calculateAverageTemp(response, limit);
            System.out.println("Средняя температура на предстоящие " + limit + " дней: " + avgTemp + "°C");
        } catch (IllegalArgumentException e) {
            System.err.println("Ошибка расчёта средней температуры: " + e.getMessage());
        }
    }


     // Преобразуем строку в double, поддерживая точку и запятую как разделитель
     private static double parseDouble(String str) {
        if (str == null || str.isEmpty()) {
            throw new IllegalArgumentException("Входная строка пуста или null");
        }
        String normalized = str.replace(',', '.');
        try {
            return Double.parseDouble(normalized);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Некорректный формат числа: " + str, e);
        }
    }
}