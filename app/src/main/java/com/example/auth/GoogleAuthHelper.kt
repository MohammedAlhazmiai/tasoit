package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.ui.theme.WhatsAppDarkGreen
import com.example.ui.theme.WhatsAppGreen
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

fun normalizePhoneToE164(rawInput: String): String? {
  val latinDigits =
    rawInput.trim().map { ch ->
      when (ch) {
        in '٠'..'٩' -> ('0' + (ch - '٠'))
        in '۰'..'۹' -> ('0' + (ch - '۰'))
        else -> ch
      }
    }.joinToString("")

  val cleaned =
    latinDigits
      .replace(" ", "")
      .replace("-", "")
      .replace("(", "")
      .replace(")", "")

  val withPlus =
    when {
      cleaned.startsWith("00") -> "+" + cleaned.drop(2)
      else -> cleaned
    }

  return if (Regex("^\\+[1-9]\\d{7,14}$").matches(withPlus)) withPlus else null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onUnauthenticated()
      return
    }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(context, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError("إعداد تسجيل الدخول غير مكتمل: default_web_client_id مفقود")
      return
    }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    try {
      val activity = context.findActivity()
      val cred =
        if (activity != null) {
          credentialManager.getCredential(activity, request).credential
        } else {
          credentialManager.getCredential(context, request).credential
        }
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("نوع بيانات الاعتماد غير متوقع")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "فشل تسجيل الدخول عبر Google")
    }
  }
}

private fun mapPhoneAuthException(e: Exception): String {
  val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
  val msg = e.message.orEmpty()
  return when {
    code == "ERROR_OPERATION_NOT_ALLOWED" || msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
      "مزود الدخول برقم الهاتف غير مفعّل في Firebase Console (Authentication -> Sign-in method -> Phone) لمشروع gen-lang-client-0019486948."
    code == "ERROR_INVALID_PHONE_NUMBER" ->
      "صيغة رقم الهاتف غير صحيحة. يرجى كتابته بالصيغة الدولية مثل +96777xxxxxxx."
    code == "ERROR_TOO_MANY_REQUESTS" || code == "ERROR_QUOTA_EXCEEDED" ->
      "تم تجاوز حد رسائل التحقق مؤقتاً. يرجى الانتظار قليلاً ثم إعادة المحاولة."
    code == "ERROR_INVALID_VERIFICATION_CODE" ->
      "رمز التحقق غير صحيح. يرجى مراجعة الرسالة النصية والمحاولة مجدداً."
    code == "ERROR_SESSION_EXPIRED" ->
      "انتهت صلاحية رمز التحقق. يرجى طلب رمز جديد."
    code == "ERROR_APP_NOT_AUTHORIZED" || msg.contains("SHA", ignoreCase = true) ->
      "بصمة التطبيق غير مسجلة في مشروع Firebase. يرجى إضافة SHA-1 و SHA-256 في إعدادات المشروع."
    msg.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
      "إرسال رسائل SMS الدولية يتطلب تفعيل خطة الدفع (Blaze) في مشروع Firebase. يمكنك الدخول مجاناً وفوراً باستخدام تبويب \"حساب Google\"."
    else -> e.localizedMessage ?: "تعذر التحقق من رقم الهاتف عبر SMS"
  }
}

fun sendPhoneVerificationCode(
  context: Context,
  rawPhone: String,
  resendToken: PhoneAuthProvider.ForceResendingToken?,
  scope: CoroutineScope,
  onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken, formattedPhone: String) -> Unit,
  onAutoVerified: () -> Unit,
  onError: (String) -> Unit,
) {
  val activity = context.findActivity()
  if (activity == null) {
    onError("تعذر العثور على شاشة التطبيق لإكمال التحقق الأمني.")
    return
  }
  val e164Phone = normalizePhoneToE164(rawPhone)
  if (e164Phone == null) {
    onError("أدخل رقم الهاتف مع رمز الدولة الدولي، مثال: +967771234567")
    return
  }

  val callbacks =
    object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
      override fun onVerificationCompleted(credential: PhoneAuthCredential) {
        scope.launch {
          try {
            Firebase.auth.signInWithCredential(credential).await()
            onAutoVerified()
          } catch (e: Exception) {
            Log.e("PhoneAuth", "Auto sign-in with phone credential failed", e)
            onError(mapPhoneAuthException(e))
          }
        }
      }

      override fun onVerificationFailed(e: FirebaseException) {
        Log.e("PhoneAuth", "Phone verification failed", e)
        onError(mapPhoneAuthException(e))
      }

      override fun onCodeSent(
        verificationId: String,
        token: PhoneAuthProvider.ForceResendingToken,
      ) {
        onCodeSent(verificationId, token, e164Phone)
      }
    }

  val optionsBuilder =
    PhoneAuthOptions.newBuilder(Firebase.auth)
      .setPhoneNumber(e164Phone)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(callbacks)

  if (resendToken != null) {
    optionsBuilder.setForceResendingToken(resendToken)
  }

  PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
}

fun verifyPhoneOtpAndSignIn(
  verificationId: String,
  rawOtp: String,
  scope: CoroutineScope,
  onAuthSuccess: () -> Unit,
  onError: (String) -> Unit,
) {
  val cleanOtp =
    rawOtp.trim().map { ch ->
      when (ch) {
        in '٠'..'٩' -> ('0' + (ch - '٠'))
        in '۰'..'۹' -> ('0' + (ch - '۰'))
        else -> ch
      }
    }.filter { it.isDigit() }.joinToString("")

  if (cleanOtp.length < 6) {
    onError("أدخل رمز التحقق المكون من 6 أرقام من الرسالة النصية.")
    return
  }

  scope.launch {
    try {
      val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
      Firebase.auth.signInWithCredential(credential).await()
      onAuthSuccess()
    } catch (e: FirebaseAuthInvalidCredentialsException) {
      Log.w("PhoneAuth", "Invalid OTP entered", e)
      onError(mapPhoneAuthException(e))
    } catch (e: Exception) {
      Log.e("PhoneAuth", "OTP verification failed", e)
      onError(mapPhoneAuthException(e))
    }
  }
}

fun signOutUser(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }
  var isCheckingAuto by remember { mutableStateOf(true) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  var authMode by remember { mutableIntStateOf(0) } // 0 = Google, 1 = Admin Phone SMS OTP
  var phoneInput by remember { mutableStateOf("+967") }
  var otpInput by remember { mutableStateOf("") }
  var verificationId by remember { mutableStateOf<String?>(null) }
  var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
  var formattedTargetPhone by remember { mutableStateOf("") }
  var resendCountdown by remember { mutableIntStateOf(0) }

  LaunchedEffect(resendCountdown) {
    if (resendCountdown > 0) {
      delay(1000L)
      resendCountdown -= 1
    }
  }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = {
        isCheckingAuto = false
        onAuthSuccess()
      },
      onUnauthenticated = { isCheckingAuto = false },
      scope = scope,
    )
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(WhatsAppDarkGreen, Color(0xFF0A3D36), MaterialTheme.colorScheme.background)
          )
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .verticalScroll(rememberScrollState())
        .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
      shape = RoundedCornerShape(28.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier = Modifier.size(72.dp).clip(CircleShape).background(WhatsAppGreen.copy(alpha = 0.15f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Poll,
            contentDescription = "شعار إدارة مسابقات القنوات",
            tint = WhatsAppDarkGreen,
            modifier = Modifier.size(40.dp),
          )
        }

        Text(
          text = "مدير مسابقات قنوات واتساب",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )

        Text(
          text =
            "أنشئ مسابقتك، أدر المتسابقين بالترقيم التلقائي، وانشرها في قناتك مع المراقب الذكي لمكافحة الرشق والتكرار.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          FeatureBullet(
            icon = Icons.Default.Security,
            text = "منع التصويت الوهمي وبوتات الرشق عبر التحقق من الحساب ومراقبة الذكاء الاصطناعي",
          )
          FeatureBullet(
            icon = Icons.Default.VerifiedUser,
            text = "دخول موثق للمشرف برقم الهاتف SMS أو Google، واشتراط متابعة القناة للمصوتين",
          )
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = authMode == 0,
            onClick = {
              authMode = 0
              errorMessage = null
            },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            modifier = Modifier.testTag("auth_tab_google"),
          ) {
            Text("حساب Google")
          }
          SegmentedButton(
            selected = authMode == 1,
            onClick = {
              authMode = 1
              errorMessage = null
            },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            modifier = Modifier.testTag("auth_tab_phone"),
          ) {
            Text("هاتف المشرف SMS")
          }
        }

        if (errorMessage != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = errorMessage!!,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        if (authMode == 0) {
          Button(
            onClick = {
              errorMessage = null
              isLoading = true
              onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                  isLoading = false
                  onAuthSuccess()
                },
                onAuthError = { msg ->
                  isLoading = false
                  errorMessage = msg
                },
                scope = scope,
                onAuthCancelled = { isLoading = false },
              )
            },
            enabled = !isLoading && !isCheckingAuto,
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("google_sign_in_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
          ) {
            if (isLoading || isCheckingAuto) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White,
                strokeWidth = 2.dp,
              )
            } else {
              Text("تسجيل الدخول عبر Google", fontWeight = FontWeight.Bold)
            }
          }
        } else {
          if (verificationId == null) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              OutlinedTextField(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                label = { Text("رقم هاتف مشرف القناة (مع رمز الدولة)") },
                placeholder = { Text("+967771234567") },
                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().testTag("phone_number_input"),
              )
            }

            Text(
              text = "ستصلك رسالة نصية SMS تحتوي على رمز تحقق من 6 أرقام لتسجيل دخول المشرف.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxWidth(),
            )

            Button(
              onClick = {
                errorMessage = null
                isLoading = true
                sendPhoneVerificationCode(
                  context = context,
                  rawPhone = phoneInput,
                  resendToken = null,
                  scope = scope,
                  onCodeSent = { vId, token, formatted ->
                    isLoading = false
                    verificationId = vId
                    resendToken = token
                    formattedTargetPhone = formatted
                    resendCountdown = 60
                    otpInput = ""
                  },
                  onAutoVerified = {
                    isLoading = false
                    onAuthSuccess()
                  },
                  onError = { msg ->
                    isLoading = false
                    errorMessage = msg
                  },
                )
              },
              enabled = !isLoading && !isCheckingAuto,
              modifier = Modifier.fillMaxWidth().height(54.dp).testTag("send_otp_button"),
              shape = RoundedCornerShape(16.dp),
              colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
            ) {
              if (isLoading || isCheckingAuto) {
                CircularProgressIndicator(
                  modifier = Modifier.size(22.dp),
                  color = Color.White,
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("إرسال كود التحقق SMS", fontWeight = FontWeight.Bold)
              }
            }
          } else {
            Surface(
              color = WhatsAppGreen.copy(alpha = 0.1f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "تم إرسال رمز التحقق عبر رسالة نصية إلى: $formattedTargetPhone",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = WhatsAppDarkGreen,
                modifier = Modifier.padding(12.dp),
              )
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              OutlinedTextField(
                value = otpInput,
                onValueChange = { if (it.length <= 6) otpInput = it },
                label = { Text("كود التحقق (6 أرقام)") },
                placeholder = { Text("123456") },
                leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().testTag("otp_code_input"),
              )
            }

            Button(
              onClick = {
                val activeId = verificationId ?: return@Button
                errorMessage = null
                isLoading = true
                verifyPhoneOtpAndSignIn(
                  verificationId = activeId,
                  rawOtp = otpInput,
                  scope = scope,
                  onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                  },
                  onError = { msg ->
                    isLoading = false
                    errorMessage = msg
                  },
                )
              },
              enabled = !isLoading,
              modifier = Modifier.fillMaxWidth().height(54.dp).testTag("verify_otp_button"),
              shape = RoundedCornerShape(16.dp),
              colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
            ) {
              if (isLoading) {
                CircularProgressIndicator(
                  modifier = Modifier.size(22.dp),
                  color = Color.White,
                  strokeWidth = 2.dp,
                )
              } else {
                Text("تأكيد الكود والدخول", fontWeight = FontWeight.Bold)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TextButton(
                onClick = {
                  errorMessage = null
                  isLoading = true
                  sendPhoneVerificationCode(
                    context = context,
                    rawPhone = formattedTargetPhone.ifBlank { phoneInput },
                    resendToken = resendToken,
                    scope = scope,
                    onCodeSent = { vId, token, formatted ->
                      isLoading = false
                      verificationId = vId
                      resendToken = token
                      formattedTargetPhone = formatted
                      resendCountdown = 60
                    },
                    onAutoVerified = {
                      isLoading = false
                      onAuthSuccess()
                    },
                    onError = { msg ->
                      isLoading = false
                      errorMessage = msg
                    },
                  )
                },
                enabled = !isLoading && resendCountdown == 0,
                modifier = Modifier.testTag("resend_otp_button"),
              ) {
                Text(
                  if (resendCountdown > 0) "إعادة الإرسال ($resendCountdown ث)" else "إعادة إرسال الرمز"
                )
              }

              TextButton(
                onClick = {
                  verificationId = null
                  resendToken = null
                  otpInput = ""
                  errorMessage = null
                },
                enabled = !isLoading,
              ) {
                Text("تغيير الرقم")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FeatureBullet(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = WhatsAppGreen,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.width(10.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
