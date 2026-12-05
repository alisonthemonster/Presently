package journal.gratitude.com.gratitudejournal.reminders.onboarding.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_ADVANCED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_COMPLETED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_DISMISSED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_PERMISSION_DENIED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_PERMISSION_GRANTED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_PERMISSION_RESULT
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_STEP_COMPLETED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_STEP_VIEWED
import journal.gratitude.com.gratitudejournal.logging.REMINDER_ONBOARDING_VIEWED
import journal.gratitude.com.gratitudejournal.reminders.onboarding.data.ReminderOnboardingRepository
import journal.gratitude.com.gratitudejournal.reminders.onboarding.domain.BuildReminderOnboardingStepsUseCase
import journal.gratitude.com.gratitudejournal.reminders.onboarding.domain.ReminderOnboardingStep
import journal.gratitude.com.gratitudejournal.reminders.onboarding.domain.ReminderPermissionSnapshot
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class ReminderOnboardingViewModel @Inject constructor(
    private val repository: ReminderOnboardingRepository,
    private val analytics: AnalyticsLogger,
    private val buildReminderOnboardingSteps: BuildReminderOnboardingStepsUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(ReminderOnboardingState())
    val state: StateFlow<ReminderOnboardingState> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<ReminderOnboardingEffect>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val effects: SharedFlow<ReminderOnboardingEffect> = _effects.asSharedFlow()

    private lateinit var permissionSnapshot: ReminderPermissionSnapshot
    private var completed = false
    private var hasUserEditedTime = false

    init {
        viewModelScope.launch {
            val savedTime = repository.getNotificationTime()
            if (!hasUserEditedTime) {
                _state.update { it.copy(selectedTime = savedTime) }
            }
        }
    }

    fun start(snapshot: ReminderPermissionSnapshot) {
        permissionSnapshot = snapshot
        if (_state.value.isStarted) {
            refreshSteps()
            return
        }

        viewModelScope.launch {
            repository.markReminderOnboardingSeen()
        }
        analytics.recordEvent(REMINDER_ONBOARDING_VIEWED)

        _state.update {
            it.copy(
                steps = buildReminderOnboardingSteps(snapshot),
                isStarted = true
            )
        }
        recordStepViewed(_state.value.currentStep)
    }

    fun onTimeChanged(time: LocalTime) {
        hasUserEditedTime = true
        _state.update { it.copy(selectedTime = time) }
    }

    fun onTimeSaved() {
        val selectedTime = _state.value.selectedTime
        viewModelScope.launch {
            repository.setNotificationTime(selectedTime)
        }
        recordStepCompleted(ReminderOnboardingStep.TIME)
        moveFromTimeStep()
    }

    fun onPrimaryActionClicked() {
        when (_state.value.currentStep) {
            ReminderOnboardingStep.TIME -> onTimeSaved()
            ReminderOnboardingStep.NOTIFICATIONS -> {
                if (
                    _state.value.notificationPermissionDenied ||
                    !permissionSnapshot.canRequestNotificationPermission
                ) {
                    _effects.tryEmit(ReminderOnboardingEffect.OpenNotificationSettings)
                } else {
                    _effects.tryEmit(ReminderOnboardingEffect.RequestNotificationPermission)
                }
            }
            ReminderOnboardingStep.EXACT_ALARM -> {
                _effects.tryEmit(ReminderOnboardingEffect.OpenExactAlarmSettings)
            }
            ReminderOnboardingStep.SUCCESS -> onDoneClicked()
        }
    }

    fun onNotificationPermissionDialogResult(granted: Boolean) {
        if (granted) {
            recordPermissionResult(permission = NOTIFICATION_PERMISSION, granted = true)
            analytics.recordEvent(REMINDER_ONBOARDING_PERMISSION_GRANTED)
            permissionSnapshot = permissionSnapshot.copy(
                notificationsEnabled = true,
                canRequestNotificationPermission = false
            )
            _state.update { it.copy(notificationPermissionDenied = false) }
            recordStepCompleted(ReminderOnboardingStep.NOTIFICATIONS)
            advanceFromNotificationStep()
        } else {
            recordPermissionResult(permission = NOTIFICATION_PERMISSION, granted = false)
            analytics.recordEvent(REMINDER_ONBOARDING_PERMISSION_DENIED)
            _state.update { it.copy(notificationPermissionDenied = true) }
        }
    }

    fun onNotificationSettingsResult(enabled: Boolean) {
        permissionSnapshot = permissionSnapshot.copy(notificationsEnabled = enabled)
        if (enabled) {
            recordPermissionResult(permission = NOTIFICATION_PERMISSION, granted = true)
            analytics.recordEvent(REMINDER_ONBOARDING_PERMISSION_GRANTED)
            _state.update { it.copy(notificationPermissionDenied = false) }
            recordStepCompleted(ReminderOnboardingStep.NOTIFICATIONS)
            advanceFromNotificationStep()
        } else {
            recordPermissionResult(permission = NOTIFICATION_PERMISSION, granted = false)
            analytics.recordEvent(REMINDER_ONBOARDING_PERMISSION_DENIED)
            _state.update { it.copy(notificationPermissionDenied = true) }
            refreshSteps()
        }
    }

    fun onExactAlarmSettingsResult(granted: Boolean) {
        permissionSnapshot = permissionSnapshot.copy(exactAlarmGranted = granted)
        if (granted) {
            recordPermissionResult(permission = EXACT_ALARM_PERMISSION, granted = true)
            analytics.recordEvent(REMINDER_ONBOARDING_PERMISSION_GRANTED)
            _state.update { it.copy(exactAlarmPermissionDenied = false) }
            recordStepCompleted(ReminderOnboardingStep.EXACT_ALARM)
            showSuccess()
        } else {
            recordPermissionResult(permission = EXACT_ALARM_PERMISSION, granted = false)
            analytics.recordEvent(REMINDER_ONBOARDING_PERMISSION_DENIED)
            _state.update { it.copy(exactAlarmPermissionDenied = true) }
            refreshSteps()
        }
    }

    fun onSkipForNowClicked() {
        if (_state.value.currentStep == ReminderOnboardingStep.EXACT_ALARM) {
            showSuccess()
            return
        }
        analytics.recordEvent(REMINDER_ONBOARDING_DISMISSED)
        _effects.tryEmit(ReminderOnboardingEffect.Dismiss)
    }

    fun onDismissRequested() {
        analytics.recordEvent(REMINDER_ONBOARDING_DISMISSED)
        _effects.tryEmit(ReminderOnboardingEffect.Dismiss)
    }

    fun onDoneClicked() {
        _effects.tryEmit(ReminderOnboardingEffect.Dismiss)
    }

    private fun moveFromTimeStep() {
        refreshSteps()
        val nextStep = _state.value.steps.getOrNull(_state.value.currentStepIndex + 1)
            ?: ReminderOnboardingStep.SUCCESS

        if (nextStep == ReminderOnboardingStep.SUCCESS) {
            showSuccess()
        } else {
            moveToStep(nextStep)
        }
    }

    private fun advanceFromNotificationStep() {
        val steps = buildReminderOnboardingSteps(permissionSnapshot)
        _state.update { it.copy(steps = steps) }
        val nextStep = when {
            steps.contains(ReminderOnboardingStep.EXACT_ALARM) -> ReminderOnboardingStep.EXACT_ALARM
            else -> ReminderOnboardingStep.SUCCESS
        }

        if (nextStep == ReminderOnboardingStep.SUCCESS) {
            showSuccess()
        } else {
            moveToStep(nextStep)
        }
    }

    private fun showSuccess() {
        if (!completed) {
            completed = true
            analytics.recordEvent(REMINDER_ONBOARDING_COMPLETED)
            viewModelScope.launch {
                repository.enableAndScheduleReminders()
            }
        }
        if (_state.value.currentStep != ReminderOnboardingStep.SUCCESS) {
            recordStepViewed(ReminderOnboardingStep.SUCCESS)
        }
        _state.update {
            val steps = if (it.steps.contains(ReminderOnboardingStep.SUCCESS)) {
                it.steps
            } else {
                it.steps + ReminderOnboardingStep.SUCCESS
            }
            it.copy(
                steps = steps,
                currentStep = ReminderOnboardingStep.SUCCESS
            )
        }
    }

    private fun refreshSteps() {
        _state.update {
            val steps = buildReminderOnboardingSteps(permissionSnapshot)
            val fallbackStep = when {
                steps.contains(it.currentStep) -> it.currentStep
                steps.contains(ReminderOnboardingStep.EXACT_ALARM) -> ReminderOnboardingStep.EXACT_ALARM
                else -> ReminderOnboardingStep.SUCCESS
            }
            it.copy(steps = steps, currentStep = fallbackStep)
        }
    }

    private fun moveToStep(step: ReminderOnboardingStep) {
        val current = _state.value.currentStep
        if (current != step) {
            analytics.recordEvent(REMINDER_ONBOARDING_ADVANCED)
            recordStepViewed(step)
        }
        _state.update { it.copy(currentStep = step) }
    }

    private fun recordStepViewed(step: ReminderOnboardingStep) {
        analytics.recordEvent(
            REMINDER_ONBOARDING_STEP_VIEWED,
            mapOf(STEP_KEY to step.analyticsValue)
        )
    }

    private fun recordStepCompleted(step: ReminderOnboardingStep) {
        analytics.recordEvent(
            REMINDER_ONBOARDING_STEP_COMPLETED,
            mapOf(STEP_KEY to step.analyticsValue)
        )
    }

    private fun recordPermissionResult(permission: String, granted: Boolean) {
        analytics.recordEvent(
            REMINDER_ONBOARDING_PERMISSION_RESULT,
            mapOf(
                PERMISSION_KEY to permission,
                RESULT_KEY to if (granted) GRANTED_RESULT else DENIED_RESULT
            )
        )
    }

    private val ReminderOnboardingStep.analyticsValue: String
        get() = when (this) {
            ReminderOnboardingStep.TIME -> "time"
            ReminderOnboardingStep.NOTIFICATIONS -> "notifications"
            ReminderOnboardingStep.EXACT_ALARM -> "exact_alarm"
            ReminderOnboardingStep.SUCCESS -> "success"
        }

    companion object {
        private const val STEP_KEY = "step"
        private const val PERMISSION_KEY = "permission"
        private const val RESULT_KEY = "result"
        private const val NOTIFICATION_PERMISSION = "notifications"
        private const val EXACT_ALARM_PERMISSION = "exact_alarm"
        private const val GRANTED_RESULT = "granted"
        private const val DENIED_RESULT = "denied"
    }
}
