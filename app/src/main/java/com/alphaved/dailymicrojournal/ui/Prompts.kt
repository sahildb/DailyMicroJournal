package com.alphaved.dailymicrojournal.ui

import com.alphaved.dailymicrojournal.data.Draft

const val PROMPT_QUESTION = "question"
const val PROMPT_GRATITUDE = "gratitude"

private val Questions = listOf(
    "What made you smile today?",
    "What is one thing you learned today?",
    "Who made your day a little better?",
    "What was the calmest moment of your day?",
    "What are you looking forward to?",
    "What did you do just for yourself?",
    "What would you like to remember about today?",
)

/** Starts a blank entry off with the chosen prompt. Anything already written is left alone. */
fun Draft.withPrompt(prompt: String?, day: Long): Draft = when {
    title.isNotBlank() || content.isNotBlank() -> this
    // The question follows the day, so it stays the same however often the form is opened.
    prompt == PROMPT_QUESTION -> copy(title = Questions[day.mod(Questions.size)])
    prompt == PROMPT_GRATITUDE -> copy(title = "Three little things", content = "1. \n2. \n3. ")
    else -> this
}
