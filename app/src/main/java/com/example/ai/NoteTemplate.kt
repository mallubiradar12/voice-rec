package com.example.ai

enum class NoteTemplate(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val promptInstruction: String
) {
    MEETING_MINUTES(
        id = "MEETING_MINUTES",
        displayName = "Meeting Minutes",
        shortLabel = "Minutes",
        description = "Structured agenda, discussion points, decisions made, and owners.",
        promptInstruction = """
            Format the transcript as clean, professional Meeting Minutes using plain text headings (no markdown # symbols or ** asterisks). Include these exact sections:
            MEETING OVERVIEW
            (2 concise sentences summarizing purpose and context)

            KEY DISCUSSION POINTS
            - Bullet points covering the main topics discussed

            DECISIONS MADE
            - Clear list of agreements or decisions (state "None explicitly stated" if none)

            ACTION ITEMS & OWNERS
            [ ] Specific tasks with owner/deadline if mentioned

            NEXT STEPS
            - Upcoming follow-ups or meetings
        """.trimIndent()
    ),
    STUDY_NOTES(
        id = "STUDY_NOTES",
        displayName = "Study Notes",
        shortLabel = "Study",
        description = "Core concepts, definitions, key takeaways, and review questions.",
        promptInstruction = """
            Format the transcript as clear, student-friendly Study Notes using plain text headings (no markdown # symbols or ** asterisks). Include these exact sections:
            TOPIC OVERVIEW
            (Concise summary of the core subject)

            KEY CONCEPTS & DEFINITIONS
            - Concept: brief explanation

            IMPORTANT TAKEAWAYS
            - High-value facts, formulas, examples, or insights

            QUICK REVIEW QUESTIONS
            1. Thoughtful comprehension question based on the content
            2. Another review question
            3. A third review question (with brief answer hints in parentheses)
        """.trimIndent()
    ),
    INTERVIEW_HIGHLIGHTS(
        id = "INTERVIEW_HIGHLIGHTS",
        displayName = "Interview Highlights",
        shortLabel = "Interview",
        description = "Snapshot, major themes, notable quotes, and follow-up questions.",
        promptInstruction = """
            Format the transcript as insightful Interview Highlights using plain text headings (no markdown # symbols or ** asterisks). Include these exact sections:
            INTERVIEW SNAPSHOT
            (2-3 sentences summarizing who/what this conversation covered)

            MAIN THEMES & INSIGHTS
            - Key stories, perspectives, or strengths shared

            NOTABLE QUOTES
            - "..." (short verbatim or closely paraphrased lines from the transcript)

            AREAS TO PROBE / FOLLOW-UP QUESTIONS
            - Smart follow-up questions or clarifications worth asking next
        """.trimIndent()
    ),
    TODO_LIST(
        id = "TODO_LIST",
        displayName = "To-Do List",
        shortLabel = "To-Do",
        description = "Prioritized checklist of tasks, deadlines, and open dependencies.",
        promptInstruction = """
            Extract an actionable To-Do List from the transcript using plain text headings (no markdown # symbols or ** asterisks). Include these exact sections:
            HIGH PRIORITY
            [ ] Urgent or critical tasks (include due dates or owners if mentioned)

            TASKS & FOLLOW-UPS
            [ ] Remaining concrete tasks

            WAITING ON / OPEN QUESTIONS
            - Items blocked, undecided, or awaiting someone else's input
        """.trimIndent()
    ),
    EMAIL_DRAFT(
        id = "EMAIL_DRAFT",
        displayName = "Email Draft",
        shortLabel = "Email",
        description = "Ready-to-send recap email with subject line, summary, and next steps.",
        promptInstruction = """
            Write a polite, concise, ready-to-send follow-up email based on the transcript using plain text (no markdown # symbols or ** asterisks). Include:
            Subject: Clear and concise subject line

            Hi everyone,

            (Short opening sentence thanking participants or referencing the conversation.)

            Key Highlights:
            - Concise bullet recap

            Next Steps:
            - Owner / action / timeline if mentioned

            Please let me know if I missed anything or if you have any questions.

            Best regards,
            [Your Name]
        """.trimIndent()
    ),
    QUICK_BRIEF(
        id = "QUICK_BRIEF",
        displayName = "Quick Brief",
        shortLabel = "Brief",
        description = "Ultra-short TL;DR, top 3 takeaways, and immediate next step.",
        promptInstruction = """
            Create an ultra-concise Executive Quick Brief using plain text headings (no markdown # symbols or ** asterisks). Include:
            TL;DR
            (1-2 crisp sentences only)

            TOP 3 TAKEAWAYS
            1. Most important point
            2. Second point
            3. Third point

            IMMEDIATE NEXT ACTION
            - Single clearest action to take right now
        """.trimIndent()
    );

    fun samplePreview(title: String): String = when (this) {
        MEETING_MINUTES -> """
            [SAMPLE PREVIEW — Connect a free Groq or OpenRouter key for real output]

            MEETING OVERVIEW
            Sample minutes layout for "$title". Add your API key in AI Configuration to generate live meeting minutes from your audio or transcript.

            KEY DISCUSSION POINTS
            - Real topics extracted directly from your recording
            - Grouped concisely for easy scanning

            DECISIONS MADE
            - Agreements and conclusions highlighted automatically

            ACTION ITEMS & OWNERS
            [ ] Add a free Groq or OpenRouter key in Settings -> AI Configuration
            [ ] Tap Generate Meeting Minutes again
        """.trimIndent()

        STUDY_NOTES -> """
            [SAMPLE PREVIEW — Connect a free Groq or OpenRouter key for real output]

            TOPIC OVERVIEW
            Sample study sheet for "$title".

            KEY CONCEPTS & DEFINITIONS
            - Core ideas explained in simple language

            IMPORTANT TAKEAWAYS
            - High-value facts pulled from your lecture or voice note

            QUICK REVIEW QUESTIONS
            1. What is the main concept covered in "$title"?
            2. Which key detail should you remember for review?
        """.trimIndent()

        INTERVIEW_HIGHLIGHTS -> """
            [SAMPLE PREVIEW — Connect a free Groq or OpenRouter key for real output]

            INTERVIEW SNAPSHOT
            Sample highlight breakdown for "$title".

            MAIN THEMES & INSIGHTS
            - Major stories and strengths surfaced automatically

            NOTABLE QUOTES
            - Key memorable statements pulled straight from the transcript

            AREAS TO PROBE / FOLLOW-UP QUESTIONS
            - Smart follow-up prompts for the next round
        """.trimIndent()

        TODO_LIST -> """
            [SAMPLE PREVIEW — Connect a free Groq or OpenRouter key for real output]

            HIGH PRIORITY
            [ ] Configure a free Groq or OpenRouter key in AI Configuration

            TASKS & FOLLOW-UPS
            [ ] Generate a real checklist from "$title"
            [ ] Copy or export the list as TXT / PDF

            WAITING ON / OPEN QUESTIONS
            - Unresolved details mentioned during the recording
        """.trimIndent()

        EMAIL_DRAFT -> """
            [SAMPLE PREVIEW — Connect a free Groq or OpenRouter key for real output]

            Subject: Follow-Up & Summary — $title

            Hi everyone,

            Thanks for the great conversation today. Here is a quick recap of our key points and next steps once live AI is connected.

            Key Highlights:
            - Concise points pulled from "$title"

            Next Steps:
            - Action owners and timelines extracted automatically

            Best regards,
            [Your Name]
        """.trimIndent()

        QUICK_BRIEF -> """
            [SAMPLE PREVIEW — Connect a free Groq or OpenRouter key for real output]

            TL;DR
            Two-sentence executive brief generated from "$title" once your free API key is connected.

            TOP 3 TAKEAWAYS
            1. Primary insight or outcome
            2. Secondary supporting point
            3. Key date, risk, or decision

            IMMEDIATE NEXT ACTION
            - Open AI Configuration and connect Groq or OpenRouter
        """.trimIndent()
    }

    companion object {
        fun fromId(id: String): NoteTemplate =
            entries.firstOrNull { it.id == id } ?: MEETING_MINUTES
    }
}
