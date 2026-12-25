// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import java.util.Locale

internal data class SettingHit(val title: String, val summary: String, val route: String,
    val anchor: String = "", val aliases: String = "")

internal object SettingsSearch {
    private val entries = listOf(
        SettingHit("Исправлять случайный Shift", "Ввод текста · Автокоррекция", "INPUT", aliases = "шифт регистр случайная заглавная буква опечатка"),
        SettingHit("Обрамление выделенного текста", "Ввод текста · Настроить пары", "INPUT", aliases = "выделение кавычки скобки markdown код обратные кавычки свои пары"),
        SettingHit("Пробел после знаков", "Символы на точке · обычный и умный пробел", "KEYS", "period", "пунктуация запятая после точки умный пробел"),
        SettingHit("Символы на точке", "Свой набор знаков при удержании точки", "KEYS", "period", "точка зажатие троеточие многоточие"),
        SettingHit("Свайп от точки", "Раскладка символов · количество значков в ряду", "KEYS", "symbol-deck", "жест знаки иконки сетка"),
        SettingHit("Автозамены", "Ввод текста · свои замены и учёт регистра", "Typing", "replacements", "сокращения хх стрелка регистр"),
        SettingHit("Исправлять опечатки", "Набор текста · автокоррекция и заглавные буквы", "INPUT", "Автокоррекция", "автокоррект автоисправление пивет привет"),
        SettingHit("Подсказки слов", "Набор текста · варианты при ручном наборе", "INPUT", "Подсказки", "предложения слова продолжения"),
        SettingHit("Набор свайпом", "Жесты · проводить пальцем по буквам или удалять слово", "GESTURES", "Набор слов", "blackberry блэкберри свайп удалить слово"),
        SettingHit("Двигать курсор", "Жесты · редактирование текста с пробела", "GESTURES", "Редактирование", "курсор зажать пробел выделение стрелки"),
        SettingHit("Клавиши и эмодзи", "Раскладка · запятая, язык, цифры и эмодзи", "KEYS", "Раскладка", "убрать скрыть переключение языка"),
        SettingHit("Удержание клавиш", "Поведение клавиш · длительное нажатие и подсказки", "KEYS", "Поведение клавиш", "таймер долгое нажатие"),
        SettingHit("Раскладка для разных экранов", "Внешний вид · обычная и раздельная раскладки", "APPEARANCE", "Профиль экрана", "профиль широкий внешний внутренний сложенный раскладной цифры слева справа 123"),
        SettingHit("Шрифт клавиш", "Внешний вид · размер и толщина шрифта", "APPEARANCE", "Шрифт клавиш", "масштаб толщина текст"),
        SettingHit("Размеры и положение клавиатуры", "Профиль экрана · ширина, высота, отступ и сжатие", "APPEARANCE", "Профиль экрана", "подъём нижний отступ высота ширина сжатие"),
        SettingHit("Нижняя панель", "Панели и кнопки · стрелки, буфер и свои кнопки", "TOOLBAR", "Нижняя панель", "нижняя панель островок команды свои символы"),
        SettingHit("Тема клавиатуры", "Внешний вид · оформление, фон и границы клавиш", "APPEARANCE", "Оформление", "цвет тёмная светлая обои"),
        SettingHit("Дымка при записи", "Внешний вид · цвет, яркость и сила", "APPEARANCE", "Дымка при записи", "волна подсветка диктовка анимация"),
        SettingHit("Значок диктовки", "Внешний вид · значок феечки во время записи", "APPEARANCE", "voice-mark", "феечка иконка микрофон"),
        SettingHit("Верхняя панель", "Панели и кнопки · кнопки и порядок инструментов", "TOOLBAR", aliases = "панели верх буфер инструменты"),
        SettingHit("Плавающая панель", "Панели и кнопки · поведение в альбомном режиме", "TOOLBAR", "Голосовая панель", "плавающий режим сворачивать"),
        SettingHit("Звук и вибрация", "Звук клавиш и отклик диктовки", "SOUND", aliases = "щелчки вибро тактильный"),
        SettingHit("Модели диктовки", "Диктовка · Источник · GigaAM CTC RNNT IT Whisper Tiny", "Voice", "bag", "мешочек лапки скачать загрузить удалить переустановить импорт моделей офлайн распознавание речи"),
        SettingHit("Кнопки после диктовки", "Модели и диктовка · перевести и запомнить текст", "Voice", "dictation-actions", "перевод память блокнотик"),
        SettingHit("Правила диктовки", "Модели и диктовка · пробелы, точка и фильтр", "Voice", "dictation-options", "пробел диктовка пунктуация мат длительность минуты лимит запись"),
        SettingHit("Словарь диктовки", "Голосовой ввод · свои термины и замены", "Dictionary", aliases = "добавить термин голос имена словарь"),
        SettingHit("Свои правила", "Голосовой ввод · инструкция для обработки текста", "PersonalRules", aliases = "команды стиль стили промпт"),
        SettingHit("Разрешение на микрофон", "Модели и диктовка · доступ к записи", "Voice", "mic", "звук микрофона разрешения"),
    )

    private val nonWord = Regex("[^\\p{L}\\p{N}]+")
    private fun normalize(value: String) = value.lowercase(Locale.ROOT).replace('ё', 'е')
        .replace(nonWord, " ").trim()

    fun find(query: String): List<SettingHit> {
        val phrase = normalize(query)
        if (phrase.isEmpty()) return emptyList()
        val terms = phrase.split(' ').distinct()
        return entries.mapNotNull { item ->
            val title = normalize(item.title)
            val text = normalize("${item.title} ${item.summary} ${item.aliases}")
            if (!terms.all { it in text }) return@mapNotNull null
            val rank = when {
                title == phrase -> 0
                title.startsWith(phrase) -> 1
                phrase in title -> 2
                terms.all { it in title } -> 3
                else -> 4
            }
            item to rank
        }.sortedBy { it.second }.take(10).map { it.first }
    }
}
