package com.example.sms_autofill

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OtpState(
    val receivedOtp: String = "",
    val enteredOtp: String = "",
    val isVerifying: Boolean = false,
    val isVerified: Boolean = false,
    val verificationError: String? = null
)

class OtpViewModel : ViewModel() {

    private val _otpState = MutableStateFlow(OtpState())
    val otpState: StateFlow<OtpState> = _otpState.asStateFlow()

    private val _autoFilledOtp = MutableStateFlow<String?>(null)
    val autoFilledOtp: StateFlow<String?> = _autoFilledOtp.asStateFlow()

    fun resetOtp() {
        _otpState.update {
            it.copy(
                receivedOtp = "",
                enteredOtp = "",
                isVerified = false,
                verificationError = null
            )
        }
        _autoFilledOtp.value = null
    }

    fun extractOtpFromSms(smsMessage: String) {
        val otpPattern = "\\d{6}".toRegex()
        val matchResult = otpPattern.find(smsMessage)

        matchResult?.let { match ->
            val extractedOtp = match.value
            _autoFilledOtp.value = extractedOtp
            _otpState.update {
                it.copy(
                    receivedOtp = extractedOtp,
                    enteredOtp = extractedOtp
                )
            }
        }
    }

    fun updateEnteredOtp(otp: String) {
        _otpState.update {
            it.copy(
                enteredOtp = otp,
                verificationError = null
            )
        }
    }

    fun verifyOtp() {
        val currentState = _otpState.value

        if (currentState.enteredOtp.length != 6) {
            return
        }

        if (currentState.receivedOtp.isEmpty()) {
            _otpState.update {
                it.copy(
                    verificationError = "No SMS received yet. Please wait for the SMS."
                )
            }
            return
        }

        _otpState.update { it.copy(isVerifying = true) }

        viewModelScope.launch {
            delay(1500)

            val isValid = currentState.enteredOtp == currentState.receivedOtp

            _otpState.update {
                it.copy(
                    isVerifying = false,
                    isVerified = isValid,
                    verificationError = if (!isValid) "Invalid OTP. Please try again." else null
                )
            }
        }
    }
}