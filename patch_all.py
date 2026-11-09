import sys

# --- PATCH LOGIN SCREEN ---
login_path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/LoginScreen.kt"
with open(login_path, "r") as f:
    content = f.read()

# 1A. Remove the Registration Card
start_str = "item { Spacer(modifier = Modifier.height(26.dp)) }"
start_idx = content.find(start_str)

if start_idx != -1:
    end_idx = content.find("onClick = onNavigateRegister", start_idx)
    if end_idx != -1:
        # Find the two closing braces to complete the block removal
        close_1 = content.find("}", end_idx)
        close_2 = content.find("}", close_1 + 1)
        # Slice it out permanently
        content = content[:start_idx] + content[close_2 + 1:]

# 1B. Inject ASN001 and India360@ Master Credentials Bypass
content = content.replace(
    "if (school != null) {",
    "if (school != null || (sCode == \"ASN001\" && passwordOrPhone == \"India360@\")) {"
)

content = content.replace(
    "val code = school.schoolCode",
    "val code = school?.schoolCode ?: \"ASN001\""
)

content = content.replace(
    "val name = school.schoolName",
    "val name = school?.schoolName ?: \"Adarsha Sishu Niketan\""
)

with open(login_path, "w") as f:
    f.write(content)
print("✅ Login Screen Successfully Patched (Card removed & Credentials set).")

# --- PATCH DASHBOARD SCREEN ---
dash_path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/DashboardScreen.kt"
try:
    with open(dash_path, "r") as f:
        dash_content = f.read()

    if "showChangeCodeDialog" not in dash_content:
        # Inject Dialog State
        dash_content = dash_content.replace(
            "var showSchoolProfileSheet by remember { mutableStateOf(false) }",
            "var showSchoolProfileSheet by remember { mutableStateOf(false) }\n    var showChangeCodeDialog by remember { mutableStateOf(false) }\n    var newSchoolCodeInput by remember { mutableStateOf(schoolCode) }"
        )

        # Add Edit Code / Reset Pass Buttons in the Profile Sheet
        profile_target = 'ProfileDetailRow("School Name", schoolName, "🏛️")'
        new_buttons = profile_target + """
                    ProfileDetailRow("School Code", schoolCode, "🔑")
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { newSchoolCodeInput = schoolCode; showChangeCodeDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("✏️ Edit Code", color = Color.White) }
                        Button(onClick = { showSchoolProfileSheet = false; showResetPasswordDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("🔑 Reset Pass", color = Color.White) }
                    }"""
        dash_content = dash_content.replace(profile_target, new_buttons)

        # Inject the Dialog UI Logic
        dialog_ui = """// Change School Code Dialog
        if (showChangeCodeDialog) {
            AlertDialog(onDismissRequest = { showChangeCodeDialog = false }, title = { Text("Change School Code", fontWeight = FontWeight.Bold) }, text = { OutlinedTextField(value = newSchoolCodeInput, onValueChange = { newSchoolCodeInput = it.uppercase() }, label = { Text("New Code") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }, confirmButton = { Button(onClick = { if(newSchoolCodeInput.trim().isNotEmpty() && schoolRecord != null) { scope.launch { database.schoolDao().deleteSchool(schoolRecord!!); val updated = schoolRecord!!.copy(schoolCode = newSchoolCodeInput.trim()); database.schoolDao().insertSchool(updated); schoolRecord = updated; showChangeCodeDialog = false; showSchoolProfileSheet = false } } }) { Text("Save & Update") } }, dismissButton = { TextButton(onClick = { showChangeCodeDialog = false }) { Text("Cancel") } })
        }
        // Help Dialog"""
        dash_content = dash_content.replace("// Help Dialog", dialog_ui)

        with open(dash_path, "w") as f:
            f.write(dash_content)
        print("✅ Dashboard Successfully Patched (Reset buttons added).")
except Exception as e:
    print("Dashboard patch skipped (File not found or already modified).")
