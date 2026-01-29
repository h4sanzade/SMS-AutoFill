package com.example.sms_autofill

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.sms_autofill.databinding.FragmentOtpBinding
import com.google.android.gms.auth.api.phone.SmsRetriever
import kotlinx.coroutines.launch
import kotlin.math.log

class OtpFragment : Fragment() {

    private var _binding: FragmentOtpBinding? = null
    private val binding get() = _binding!!

    private val viewModel: OtpViewModel by viewModels()

    private lateinit var otpBoxes: Array<EditText>
    private var smsReceiver: BroadcastReceiver? = null

    private val smsConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        when (result.resultCode) {
            Activity.RESULT_OK -> {
                val smsMessage = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
                smsMessage?.let { viewModel.extractOtpFromSms(it) }
            }

            Activity.RESULT_CANCELED -> {
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOtpBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initializeOtpBoxes()
        setupClickListeners()
        observeViewModel()
        startSmsUserConsent()
    }

    private fun initializeOtpBoxes() {
        otpBoxes = arrayOf(
            binding.otpBox1,
            binding.otpBox2,
            binding.otpBox3,
            binding.otpBox4,
            binding.otpBox5,
            binding.otpBox6
        )

        setupOtpBoxesListeners()
    }

    private fun setupOtpBoxesListeners() {
        otpBoxes.forEachIndexed { index, editText ->
            editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) {
                }

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (s?.length == 1 && index < otpBoxes.size - 1) {
                        otpBoxes[index + 1].requestFocus()
                    }
                    viewModel.updateEnteredOtp(getEnteredOtp())
                }

                override fun afterTextChanged(s: Editable?) {}
            })

            editText.setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_DEL && event.action == KeyEvent.ACTION_DOWN) {
                    if (editText.text.isEmpty() && index > 0) {
                        otpBoxes[index - 1].requestFocus()
                        otpBoxes[index - 1].text.clear()
                    }
                }
                false
            }

            if (index == otpBoxes.size - 1) {
                editText.setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_DONE) {
                        viewModel.verifyOtp()
                        true
                    } else false
                }
            }
        }
    }

    private fun setupClickListeners() {
        binding.btnVerify.setOnClickListener {
            viewModel.verifyOtp()
        }

        binding.btnResend.setOnClickListener {
            clearOtpBoxes()
            viewModel.resetOtp()
            startSmsUserConsent()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.otpState.collect { state ->
                        updateUI(state)
                    }
                }

                launch {
                    viewModel.autoFilledOtp.collect { otp ->
                        otp?.let { fillOtpBoxes(it) }
                    }
                }
            }
        }
    }

    private fun updateUI(state: OtpState) {
        binding.apply {
            if (state.receivedOtp.isNotEmpty()) {
                tvSmsStatus.text = "SMS received with OTP: ${state.receivedOtp}"
                tvSmsStatus.visibility = View.VISIBLE
            } else {
                tvSmsStatus.text = "Waiting for SMS..."
                tvSmsStatus.visibility = View.VISIBLE
            }

            btnVerify.isEnabled = state.enteredOtp.length == 6

            if (state.isVerifying) {
                btnVerify.text = "Verifying..."
                btnVerify.isEnabled = false
            } else {
                btnVerify.text = "Verify OTP"
            }

            when {
                state.isVerified -> {
                    tvVerificationStatus.text = " OTP verified successfully!"
                    tvVerificationStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), R.color.md_theme_primary)
                    )
                    tvVerificationStatus.visibility = View.VISIBLE
                }

                state.verificationError != null -> {
                    tvVerificationStatus.text = " ${state.verificationError}"
                    tvVerificationStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), R.color.md_theme_error)
                    )
                    tvVerificationStatus.visibility = View.VISIBLE
                }

                else -> {
                    tvVerificationStatus.visibility = View.GONE
                }
            }
        }
    }

    private fun fillOtpBoxes(otp: String) {
        if (otp.length == 6) {
            otp.forEachIndexed { index, char ->
                otpBoxes[index].setText(char.toString())
            }
            otpBoxes.last().requestFocus()
        }
    }

    private fun clearOtpBoxes() {
        otpBoxes.forEach { it.text.clear() }
        otpBoxes.first().requestFocus()
    }

    private fun getEnteredOtp(): String {
        return otpBoxes.joinToString("") { it.text.toString() }
    }

    private fun startSmsUserConsent() {
        val client = SmsRetriever.getClient(requireActivity())
        val task = client.startSmsUserConsent(null)

        task.addOnSuccessListener {
//            Log.e("kanan", task.result.toString())
            Log.e("kanan", "startSmsUserConsent: addOnSuccessListener")
            registerSmsReceiver()
        }.addOnFailureListener {
            Log.e("kanan", "startSmsUserConsent: addOnFailureListener")
        }.addOnCompleteListener {
            Log.e("kanan", "startSmsUserConsent: addOnCompleteListener")
        }.addOnCanceledListener {
            Log.e("kanan", "startSmsUserConsent: addOnCanceledListener")
        }
    }

    private fun registerSmsReceiver() {
        smsReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (SmsRetriever.SMS_RETRIEVED_ACTION == intent?.action) {
                    val extras = intent.extras

                    val consentIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        extras?.getParcelable(
                            SmsRetriever.EXTRA_CONSENT_INTENT,
                            Intent::class.java
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        extras?.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT)
                    }

                    consentIntent?.let {
                        try {
                            smsConsentLauncher.launch(it)
                        } catch (e: Exception) {
                        }
                    }
                }
            }
        }

        val intentFilter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(
                requireContext(),
                smsReceiver,
                intentFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } else {
            ContextCompat.registerReceiver(
                requireContext(),
                smsReceiver,
                intentFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()

        smsReceiver?.let {
            try {
                requireContext().unregisterReceiver(it)
            } catch (e: Exception) {
            }
        }

        _binding = null
    }
}


// broadcastreceiver'i ayri class'a at