package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object WhatsAppIntentHelper {
  fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "تم النسخ للحافظة — الصقه في قناتك", Toast.LENGTH_SHORT).show()
  }

  fun shareTextToWhatsApp(context: Context, text: String) {
    copyText(context, "WhatsApp Contest Post", text)
    val waIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage("com.whatsapp")
        putExtra(Intent.EXTRA_TEXT, text)
      }
    try {
      context.startActivity(waIntent)
    } catch (_: Exception) {
      val genericIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, text)
        }
      try {
        context.startActivity(Intent.createChooser(genericIntent, "نشر عبر واتساب"))
      } catch (_: Exception) {
        Toast.makeText(context, "تم نسخ النص؛ افتح واتساب للصق المنشور", Toast.LENGTH_LONG).show()
      }
    }
  }

  fun openChannelUrl(context: Context, rawUrl: String): Boolean {
    val cleanUrl = rawUrl.trim()
    if (cleanUrl.isBlank()) {
      Toast.makeText(context, "لم يتم تحديد رابط القناة", Toast.LENGTH_SHORT).show()
      return false
    }
    val normalized =
      if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) cleanUrl
      else "https://$cleanUrl"
    return try {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
      true
    } catch (_: Exception) {
      Toast.makeText(context, "تعذر فتح رابط القناة", Toast.LENGTH_SHORT).show()
      false
    }
  }

  fun sendMessageToAdminPhone(context: Context, rawPhone: String, message: String) {
    val digits = rawPhone.filter(Char::isDigit)
    if (digits.length < 7) {
      shareTextToWhatsApp(context, message)
      return
    }
    val waUri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(message)}")
    val intent =
      Intent(Intent.ACTION_VIEW, waUri).apply {
        setPackage("com.whatsapp")
      }
    try {
      context.startActivity(intent)
    } catch (_: Exception) {
      try {
        context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
      } catch (_: Exception) {
        shareTextToWhatsApp(context, message)
      }
    }
  }
}
