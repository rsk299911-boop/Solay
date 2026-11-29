package com.example.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log

class ToolExecutionEngine(private val context: Context) {
    fun executeTool(name: String, args: Map<String, Any>?): String {
        return try {
            when (name) {
                "openApp" -> openApp(args?.get("packageName") as? String)
                "searchAndCallContact" -> searchAndCallContact(args?.get("contactName") as? String)
                "sendWhatsAppMessage" -> sendWhatsAppMessage(
                    args?.get("contactName") as? String,
                    args?.get("message") as? String
                )
                "sendGmail" -> sendGmail(
                    args?.get("recipientEmail") as? String,
                    args?.get("subject") as? String,
                    args?.get("body") as? String
                )
                else -> "Error: Tool $name not found."
            }
        } catch (e: Exception) {
            Log.e("ToolEngine", "Error executing tool", e)
            "Error: ${e.message}"
        }
    }

    private fun openApp(packageName: String?): String {
        if (packageName.isNullOrBlank()) return "Package name is missing."
        // We will try to find the package by name since Gemini might send "YouTube" instead of "com.google.android.youtube"
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(0)
        
        var targetPackage: String? = null
        for (appInfo in packages) {
            val appName = pm.getApplicationLabel(appInfo).toString()
            if (appName.equals(packageName, ignoreCase = true)) {
                targetPackage = appInfo.packageName
                break
            }
        }
        
        // If not found by label, maybe they passed the actual package name
        if (targetPackage == null) {
            targetPackage = packageName
        }

        val intent = pm.getLaunchIntentForPackage(targetPackage)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Successfully launched $packageName."
        } else {
            "Could not find an app named $packageName installed on the device."
        }
    }

    private fun searchAndCallContact(contactName: String?): String {
        if (contactName.isNullOrBlank()) return "Contact name missing."
        
        val phoneNumber = findPhoneNumber(contactName)
        return if (phoneNumber != null) {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Calling $contactName at $phoneNumber."
        } else {
            "Could not find contact $contactName."
        }
    }

    private fun sendWhatsAppMessage(contactName: String?, message: String?): String {
        if (contactName.isNullOrBlank() || message.isNullOrBlank()) return "Contact or message missing."
        
        val phoneNumber = findPhoneNumber(contactName)
        return if (phoneNumber != null) {
            val url = "https://api.whatsapp.com/send?phone=$phoneNumber&text=${Uri.encode(message)}"
            val intent = Intent(Intent.ACTION_VIEW)
            intent.data = Uri.parse(url)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Opened WhatsApp to send message to $contactName."
        } else {
            "Could not find contact $contactName."
        }
    }

    private fun sendGmail(recipientEmail: String?, subject: String?, body: String?): String {
        if (recipientEmail.isNullOrBlank()) return "Email missing."
        
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject ?: "")
            putExtra(Intent.EXTRA_TEXT, body ?: "")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened email draft to $recipientEmail."
    }

    private fun findPhoneNumber(name: String): String? {
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$name%"),
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (index != -1) {
                    var number = it.getString(index)
                    // Basic cleanup for whatsapp
                    number = number.replace(Regex("[^0-9+]"), "")
                    if (!number.startsWith("+")) {
                        // Assuming US for standard. Real app would use telephony manager country code.
                        number = "+1$number"
                    }
                    return number
                }
            }
        }
        return null
    }
}
