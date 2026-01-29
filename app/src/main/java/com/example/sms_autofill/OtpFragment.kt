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
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class OtpFragment : Fragment() {

    private var _binding: FragmentOtpBinding? = null
    private val binding get() = _binding!!

    private val viewModel: OtpViewModel by viewModels()


    private lateinit var otpBoxes: Array<EditText>
    private var smsReceiver: BroadcastReceiver? = null

    private val smsConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val message = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
            message?.let { viewModel.extractOtpFromSms(it) }
        } else {
            showSnackbar("SMS denied. Please enter OTP manually.")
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

        startSmsRetriever()

        viewModel.generateNewOtp()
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
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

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
            viewModel.generateNewOtp()
            startSmsRetriever()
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

                launch {
                    viewModel.messageEvent.collect { message ->
                        showSnackbar(message)
                    }
                }
            }
        }
    }

    private fun updateUI(state: OtpState) {
        binding.apply {

            btnVerify.isEnabled = state.enteredOtp.length == 6

            if (state.isVerifying) {
                btnVerify.text = "Verifying..."
                btnVerify.isEnabled = false
            } else {
                btnVerify.text = "Verify OTP"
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

    private fun startSmsRetriever() {
        val client = SmsRetriever.getClient(requireActivity())
        client.startSmsUserConsent(null).addOnSuccessListener {
            registerSmsReceiver()
        }.addOnFailureListener {
            showSnackbar("Failed to start SMS retriever")
        }
    }

    private fun registerSmsReceiver() {
        smsReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (SmsRetriever.SMS_RETRIEVED_ACTION == intent?.action) {
                    val extras = intent.extras
                    val consentIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        extras?.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        extras?.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT)
                    }

                    try {
                        consentIntent?.let { smsConsentLauncher.launch(it) }
                    } catch (e: Exception) {
                        showSnackbar("Error launching SMS consent")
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

    private fun showSnackbar(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        smsReceiver?.let {
            try {
                requireContext().unregisterReceiver(it)
            } catch (e: Exception) {
                // Receiver already unregistered
            }
        }
        _binding = null
    }
}