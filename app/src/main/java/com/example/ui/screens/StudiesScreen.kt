package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.StudySession
import com.example.data.UiState
import com.example.ui.StudyActionState
import com.example.ui.components.FormattedAiText
import com.example.ui.components.FriendlyNoticeCard
import com.example.ui.theme.LocalLirinColors

@Composable
fun StudiesScreen(
    sessionsState: UiState<List<StudySession>>,
    activeSessionId: String?,
    actionState: StudyActionState,
    onCreateSession: (topic: String, level: String) -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onAskTutor: (StudySession, String) -> Unit,
    onAnswerQuiz: (StudySession, questionIdx: Int, optionIdx: Int) -> Unit,
    onToggleTask: (StudySession, taskIdx: Int) -> Unit
) {
    val extra = LocalLirinColors.current
    var topicInput by rememberSaveable { mutableStateOf("") }
    var selectedLevel by rememberSaveable { mutableStateOf("intermedio") }
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    var flashcardIdx by rememberSaveable(activeSessionId) { mutableIntStateOf(0) }
    var cardFlipped by rememberSaveable(activeSessionId) { mutableStateOf(false) }
    var tutorQuestion by rememberSaveable { mutableStateOf("") }

    val sessions = (sessionsState as? UiState.Success)?.data ?: emptyList()
    val activeSession = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 700.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Generador de tema de estudio
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Tutor y Plan de Estudios", style = MaterialTheme.typography.titleLarge)
                    }

                    OutlinedTextField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        label = { Text("¿Qué tema quieres dominar?") },
                        placeholder = { Text("Ej. Ecuaciones cuadráticas, Historia de América, Python...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("study_topic_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("basico" to "Básico", "intermedio" to "Intermedio", "avanzado" to "Avanzado")
                            .forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedLevel == key,
                                    onClick = { selectedLevel = key },
                                    label = { Text(label) }
                                )
                            }
                    }

                    Button(
                        onClick = {
                            val t = topicInput.trim()
                            if (t.isNotEmpty()) {
                                topicInput = ""
                                onCreateSession(t, selectedLevel)
                            }
                        },
                        enabled = topicInput.isNotBlank() && actionState !is StudyActionState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("study_generate_button")
                    ) {
                        if (actionState is StudyActionState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Preparando guía, tarjetas y quiz...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Crear guía de estudio")
                        }
                    }
                }
            }

            if (actionState is StudyActionState.Error) {
                FriendlyNoticeCard(message = actionState.message, isError = true)
            }

            // Temas guardados
            if (sessions.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions, key = { it.id }) { s ->
                        FilterChip(
                            selected = activeSession?.id == s.id,
                            onClick = { onSelectSession(s.id) },
                            label = { Text("${s.topic.take(22)} (${s.bestScorePercent}%)") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { onDeleteSession(s.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar tema de estudio",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }

            if (activeSession == null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Escribe cualquier materia o tema arriba para generar una explicación paso a paso, resumen, tarjetas de memoria, cuestionario con corrección y plan de tareas.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                // Progreso del tema activo
                val completedTasks = activeSession.studyPlanTasks.count { it.completed }
                val totalTasks = activeSession.studyPlanTasks.size
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeSession.topic, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Nivel ${activeSession.level} · Mejor nota: ${activeSession.bestScorePercent}% · Tareas: $completedTasks/$totalTasks",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("Guía", "Tarjetas", "Quiz", "Plan").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = subTab == idx,
                            onClick = { subTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(idx, 4)
                        ) {
                            Text(label)
                        }
                    }
                }

                when (subTab) {
                    0 -> {
                        // Resumen y Paso a Paso + Tutor interactivo
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Resumen claro", style = MaterialTheme.typography.titleLarge)
                                FormattedAiText(activeSession.summary, MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(6.dp))
                                Text("Explicación paso a paso", style = MaterialTheme.typography.titleLarge)
                                FormattedAiText(activeSession.stepByStepGuide, MaterialTheme.colorScheme.onSurface)
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Pregúntale al tutor paso a paso", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = tutorQuestion,
                                    onValueChange = { tutorQuestion = it },
                                    placeholder = { Text("Ej. ¿Me das un ejemplo práctico del paso 2?") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val q = tutorQuestion.trim()
                                        if (q.isNotEmpty()) {
                                            tutorQuestion = ""
                                            onAskTutor(activeSession, q)
                                        }
                                    },
                                    enabled = tutorQuestion.isNotBlank() && actionState !is StudyActionState.Loading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.HelpOutline, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Explicar duda")
                                }
                                if (actionState is StudyActionState.TutorReply) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        FormattedAiText(
                                            text = actionState.text,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // Tarjetas de memoria interactivas
                        val cards = activeSession.flashcards
                        if (cards.isEmpty()) {
                            Text("Este tema no tiene tarjetas generadas.")
                        } else {
                            val safeIdx = flashcardIdx.coerceIn(0, cards.lastIndex)
                            val card = cards[safeIdx]
                            Card(
                                onClick = { cardFlipped = !cardFlipped },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (cardFlipped) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (cardFlipped) "RESPUESTA (${safeIdx + 1}/${cards.size})"
                                            else "TARJETA ${safeIdx + 1}/${cards.size} · TOCA PARA GIRAR",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            text = if (cardFlipped) card.back else card.front,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        flashcardIdx = (safeIdx - 1).coerceAtLeast(0)
                                        cardFlipped = false
                                    },
                                    enabled = safeIdx > 0
                                ) {
                                    Text("Anterior")
                                }
                                OutlinedButton(onClick = { cardFlipped = !cardFlipped }) {
                                    Icon(Icons.Rounded.Flip, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Girar")
                                }
                                Button(
                                    onClick = {
                                        flashcardIdx = (safeIdx + 1).coerceAtMost(cards.lastIndex)
                                        cardFlipped = false
                                    },
                                    enabled = safeIdx < cards.lastIndex
                                ) {
                                    Text("Siguiente")
                                }
                            }
                        }
                    }

                    2 -> {
                        // Cuestionario con corrección inmediata
                        val questions = activeSession.quizQuestions
                        if (questions.isEmpty()) {
                            Text("Este tema no tiene preguntas aún.")
                        } else {
                            questions.forEachIndexed { qIdx, q ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("${qIdx + 1}. ${q.question}", style = MaterialTheme.typography.titleMedium)
                                        q.options.forEachIndexed { optIdx, optText ->
                                            val selected = q.selectedIndex == optIdx.toLong()
                                            val isCorrect = q.correctIndex == optIdx.toLong()
                                            val answered = q.selectedIndex >= 0L
                                            val bg = when {
                                                answered && isCorrect -> extra.successContainer
                                                answered && selected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                                                selected -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.surfaceVariant
                                            }
                                            Surface(
                                                onClick = { onAnswerQuiz(activeSession, qIdx, optIdx) },
                                                color = bg,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    if (answered && isCorrect) {
                                                        Icon(
                                                            Icons.Rounded.CheckCircle,
                                                            contentDescription = "Respuesta correcta",
                                                            tint = extra.success,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Text(optText, style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                        }
                                        AnimatedVisibility(visible = q.selectedIndex >= 0L) {
                                            val ok = q.selectedIndex == q.correctIndex
                                            FriendlyNoticeCard(
                                                message = (if (ok) "¡Correcto! " else "Revisa este punto: ") + q.explanation,
                                                isError = !ok
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // Plan de estudio y tareas
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Plan de estudio y tareas", style = MaterialTheme.typography.titleLarge)
                                activeSession.studyPlanTasks.forEachIndexed { idx, task ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Checkbox(
                                            checked = task.completed,
                                            onCheckedChange = { onToggleTask(activeSession, idx) }
                                        )
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
