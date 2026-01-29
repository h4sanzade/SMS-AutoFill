package com.example.sms_autofill

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class OtpState(
    val currentOtp: String = "",
    val enteredOtp: String = "",
    val isVerifying: Boolean = false,
    val isVerified: Boolean = false
)

class OtpViewModel : ViewModel() {

    private val _otpState = MutableStateFlow(OtpState())
    val otpState: StateFlow<OtpState> = _otpState.asStateFlow()

    private val _autoFilledOtp = MutableStateFlow<String?>(null)
    val autoFilledOtp: StateFlow<String?> = _autoFilledOtp.asStateFlow()

    private val _messageEvent = MutableSharedFlow<String>()
    val messageEvent = _messageEvent.asSharedFlow()

    fun generateNewOtp() {
        val otp = buildString {
            repeat(6) {
                append(Random.nextInt(0, 10))
            }
        }

        _otpState.update { it.copy(currentOtp = otp, enteredOtp = "", isVerified = false) }

        viewModelScope.launch {
            simulateSendingSms(otp)
        }
    }

    private suspend fun simulateSendingSms(otp: String) {
        delay(500)
        _messageEvent.emit("📱 SMS sent with OTP: $otp")

        delay(2000)
        triggerSmsArrival(otp)
    }

    private fun triggerSmsArrival(otp: String) {
        viewModelScope.launch {
            _messageEvent.emit("📬 SMS received! Tap 'Allow' to auto-fill")
        }
    }

    fun extractOtpFromSms(smsMessage: String) {
        val otpPattern = "\\d{6}".toRegex()
        val matchResult = otpPattern.find(smsMessage)

        matchResult?.let { match ->
            val extractedOtp = match.value
            _autoFilledOtp.value = extractedOtp
            _otpState.update { it.copy(enteredOtp = extractedOtp) }

            viewModelScope.launch {
                _messageEvent.emit("✅ OTP auto-filled successfully!")
            }
        }
    }

    fun updateEnteredOtp(otp: String) {
        _otpState.update { it.copy(enteredOtp = otp) }
    }

    fun verifyOtp() {
        val currentState = _otpState.value

        if (currentState.enteredOtp.length != 6) {
            viewModelScope.launch {
                _messageEvent.emit("⚠️ Please enter complete 6-digit OTP")
            }
            return
        }

        _otpState.update { it.copy(isVerifying = true) }

        viewModelScope.launch {
            delay(1500)

            val isValid = currentState.enteredOtp == currentState.currentOtp

            _otpState.update {
                it.copy(
                    isVerifying = false,
                    isVerified = isValid
                )
            }

            if (isValid) {
                _messageEvent.emit("✅ OTP Verified Successfully!")
            } else {
                _messageEvent.emit("❌ Invalid OTP. Please try again.")
            }
        }
    }

    companion object {
        const val SMS_TEMPLATE = "<#> Your OTP is: %s %s"
    }
}