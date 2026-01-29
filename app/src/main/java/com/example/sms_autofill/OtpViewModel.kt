package com.example.sms_autofill

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

    fun generateNewOtp() {
        val otp = buildString {
            repeat(6) {
                append(Random.nextInt(0, 10))
            }
        }

        _otpState.update {
            it.copy(
                currentOtp = otp,
                enteredOtp = "",
                isVerified = false
            )
        }
    }

    fun extractOtpFromSms(smsMessage: String) {
        val otpPattern = "\\d{6}".toRegex()
        val matchResult = otpPattern.find(smsMessage)

        matchResult?.let { match ->
            val extractedOtp = match.value
            _autoFilledOtp.value = extractedOtp
            _otpState.update { it.copy(enteredOtp = extractedOtp) }
        }
    }

    fun updateEnteredOtp(otp: String) {
        _otpState.update { it.copy(enteredOtp = otp) }
    }

    fun verifyOtp() {
        val currentState = _otpState.value

        if (currentState.enteredOtp.length != 6) {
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
        }
    }
}