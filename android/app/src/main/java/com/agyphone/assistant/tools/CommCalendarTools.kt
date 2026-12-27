package com.agyphone.assistant.tools

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.TimeZone

class CommCalendarTools(private val context: Context) {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "search_contacts",
            description = "Search Android contacts by name or phone number.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to prop("string", "Name or phone number substring to search"),
                ),
                required = listOf("query"),
            ),
            handler = { args ->
                val query = args.str("query")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'query'")
                searchContacts(query)
            },
        ),
        ToolDefinition(
            name = "add_contact",
            description = "Create a new contact in Android Contacts with name, phone, and optional email.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "name" to prop("string", "Contact full name"),
                    "phone" to prop("string", "Phone number"),
                    "email" to prop("string", "Optional email address"),
                ),
                required = listOf("name", "phone"),
            ),
            handler = { args ->
                val name = args.str("name") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'name'")
                val phone = args.str("phone") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'phone'")
                addContact(name, phone, args.str("email"))
            },
        ),
        ToolDefinition(
            name = "read_sms",
            description = "Read recent SMS messages, optionally filtered by sender number/address.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "limit" to prop("integer", "Maximum messages to return (default 20, max 100)"),
                    "sender" to prop("string", "Optional sender phone number substring filter"),
                ),
            ),
            handler = { args ->
                val limit = (args.int("limit") ?: 20).coerceIn(1, 100)
                readSms(limit, args.str("sender"))
            },
        ),
        ToolDefinition(
            name = "send_sms",
            description = "Send an SMS text message to a phone number.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "phone" to prop("string", "Recipient phone number"),
                    "message" to prop("string", "SMS text message body"),
                ),
                required = listOf("phone", "message"),
            ),
            handler = { args ->
                val phone = args.str("phone") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'phone'")
                val message = args.str("message") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'message'")
                sendSms(phone, message)
            },
        ),
        ToolDefinition(
            name = "make_call",
            description = "Initiate an outgoing phone call to the specified phone number.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "phone" to prop("string", "Phone number to dial"),
                ),
                required = listOf("phone"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val phone = args.str("phone") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'phone'")
                makeCall(phone)
            },
        ),
        ToolDefinition(
            name = "list_calendar_events",
            description = "List upcoming calendar events over the next daysAhead days (default 7).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "daysAhead" to prop("integer", "Number of days ahead to query (default 7, max 90)"),
                ),
            ),
            handler = { args ->
                val days = (args.int("daysAhead") ?: 7).coerceIn(1, 90)
                listCalendarEvents(days)
            },
        ),
        ToolDefinition(
            name = "create_calendar_event",
            description = "Create a new event on the phone's primary calendar.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "title" to prop("string", "Event title"),
                    "startEpochMs" to prop("integer", "Event start timestamp in epoch milliseconds"),
                    "endEpochMs" to prop("integer", "Event end timestamp in epoch milliseconds"),
                    "description" to prop("string", "Optional event description"),
                    "location" to prop("string", "Optional event location"),
                ),
                required = listOf("title", "startEpochMs", "endEpochMs"),
            ),
            handler = { args ->
                val title = args.str("title") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'title'")
                val start = args.long("startEpochMs")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'startEpochMs'")
                val end = args.long("endEpochMs")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'endEpochMs'")
                createCalendarEvent(title, start, end, args.str("description"), args.str("location"))
            },
        ),
    )

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun searchContacts(query: String): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) {
            return ToolExecutionResult.error("READ_CONTACTS permission not granted.")
        }
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
            "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        val arg = "%${query.trim()}%"

        val results = mutableListOf<Triple<Long, String, String>>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                arrayOf(arg, arg),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && results.size < 50) {
                    results.add(
                        Triple(
                            cursor.getLong(idIdx),
                            cursor.getString(nameIdx).orEmpty(),
                            cursor.getString(numIdx).orEmpty(),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            return ToolExecutionResult.error("Contacts query failed: ${e.message}")
        }

        val out = buildJsonObject {
            put("count", results.size)
            put(
                "contacts",
                buildJsonArray {
                    for ((id, name, phone) in results) {
                        add(
                            buildJsonObject {
                                put("id", id)
                                put("name", name)
                                put("phone", phone)
                            },
                        )
                    }
                },
            )
        }
        return ToolExecutionResult.text(out.toString())
    }

    private fun addContact(name: String, phone: String, email: String?): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.WRITE_CONTACTS)) {
            return ToolExecutionResult.error("WRITE_CONTACTS permission not granted.")
        }
        return try {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build(),
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build(),
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                    )
                    .build(),
            )
            if (!email.isNullOrBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                        .withValue(
                            ContactsContract.CommonDataKinds.Email.TYPE,
                            ContactsContract.CommonDataKinds.Email.TYPE_HOME,
                        )
                        .build(),
                )
            }
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            ToolExecutionResult.text("Added contact: $name ($phone)")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to add contact: ${e.message}")
        }
    }

    private fun readSms(limit: Int, sender: String?): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.READ_SMS)) {
            return ToolExecutionResult.error("READ_SMS permission not granted.")
        }
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
        )
        val selection = if (!sender.isNullOrBlank()) "${Telephony.Sms.ADDRESS} LIKE ?" else null
        val selectionArgs = if (!sender.isNullOrBlank()) arrayOf("%${sender.trim()}%") else null

        val rows = buildJsonArray {
            try {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    "${Telephony.Sms.DATE} DESC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                    val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                    val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                    val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                    val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                    var count = 0
                    while (cursor.moveToNext() && count < limit) {
                        val typeCode = cursor.getInt(typeIdx)
                        val direction = if (typeCode == Telephony.Sms.MESSAGE_TYPE_SENT) "sent" else "received"
                        add(
                            buildJsonObject {
                                put("id", cursor.getLong(idIdx))
                                put("address", cursor.getString(addrIdx).orEmpty())
                                put("body", cursor.getString(bodyIdx).orEmpty())
                                put("timestamp", cursor.getLong(dateIdx))
                                put("direction", direction)
                            },
                        )
                        count++
                    }
                }
            } catch (e: Exception) {
                return ToolExecutionResult.error("Failed to read SMS: ${e.message}")
            }
        }
        return ToolExecutionResult.text(
            buildJsonObject {
                put("count", rows.size)
                put("messages", rows)
            }.toString(),
        )
    }

    private fun sendSms(phone: String, message: String): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.SEND_SMS)) {
            return ToolExecutionResult.error("SEND_SMS permission not granted.")
        }
        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return ToolExecutionResult.error("SmsManager unavailable on this device")

            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phone, null, message, null, null)
            }
            ToolExecutionResult.text("SMS sent to $phone (${message.length} chars)")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to send SMS: ${e.message}")
        }
    }

    private fun makeCall(phone: String): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.CALL_PHONE)) {
            return ToolExecutionResult.error("CALL_PHONE permission not granted.")
        }
        return try {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(phone)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult.text("Calling $phone")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to place call: ${e.message}")
        }
    }

    private fun listCalendarEvents(daysAhead: Int): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.READ_CALENDAR)) {
            return ToolExecutionResult.error("READ_CALENDAR permission not granted.")
        }
        val now = System.currentTimeMillis()
        val end = now + daysAhead * 86_400_000L
        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, now)
        ContentUris.appendId(uriBuilder, end)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
        )

        val events = buildJsonArray {
            try {
                context.contentResolver.query(
                    uriBuilder.build(),
                    projection,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                    val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                    val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                    val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                    val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                    val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                    var count = 0
                    while (cursor.moveToNext() && count < 100) {
                        add(
                            buildJsonObject {
                                put("eventId", cursor.getLong(idIdx))
                                put("title", cursor.getString(titleIdx).orEmpty())
                                put("startEpochMs", cursor.getLong(beginIdx))
                                put("endEpochMs", cursor.getLong(endIdx))
                                put("location", cursor.getString(locIdx).orEmpty())
                                put("description", cursor.getString(descIdx).orEmpty())
                            },
                        )
                        count++
                    }
                }
            } catch (e: Exception) {
                return ToolExecutionResult.error("Failed to query calendar: ${e.message}")
            }
        }

        return ToolExecutionResult.text(
            buildJsonObject {
                put("daysAhead", daysAhead)
                put("count", events.size)
                put("events", events)
            }.toString(),
        )
    }

    private fun createCalendarEvent(
        title: String,
        startEpochMs: Long,
        endEpochMs: Long,
        description: String?,
        location: String?,
    ): ToolExecutionResult {
        if (!hasPermission(Manifest.permission.WRITE_CALENDAR)) {
            return ToolExecutionResult.error("WRITE_CALENDAR permission not granted.")
        }
        val calendarId = findPrimaryCalendarId()
            ?: return ToolExecutionResult.error("No writable calendar account found on this device.")
        return try {
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DTSTART, startEpochMs)
                put(CalendarContract.Events.DTEND, endEpochMs)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                if (!description.isNullOrBlank()) {
                    put(CalendarContract.Events.DESCRIPTION, description)
                }
                if (!location.isNullOrBlank()) {
                    put(CalendarContract.Events.EVENT_LOCATION, location)
                }
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: return ToolExecutionResult.error("Calendar provider rejected event insert")
            ToolExecutionResult.text("Created calendar event '$title' (uri=$uri)")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to create calendar event: ${e.message}")
        }
    }

    private fun findPrimaryCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        var fallbackId: Long? = null
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                if (fallbackId == null) fallbackId = id
                if (cursor.getInt(primaryIdx) == 1) return id
            }
        }
        return fallbackId
    }
}
