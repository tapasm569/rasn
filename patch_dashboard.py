import re
path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/DashboardScreen.kt"
with open(path, "r") as f:
    content = f.read()

# 1. Inject state variables if missing
if "var showChangeCodeDialog" not in content:
    content = content.replace(
        "var showSchoolProfileSheet by remember { mutableStateOf(false) }",
        "var showSchoolProfileSheet by remember { mutableStateOf(false) }\n    var showChangeCodeDialog by remember { mutableStateOf(false) }\n    var newSchoolCodeInput by remember { mutableStateOf(schoolCode) }"
    )

# 2. Add Edit Code and Reset Password buttons side-by-side in Profile Sheet
pattern = re.compile(r'ProfileDetailRow\("School Name".*?Close Profile", color = Color\.White, fontWeight = FontWeight\.Bold\)\n\s*\}', re.DOTALL)

new_block = """ProfileDetailRow("School Name", schoolName, "🏛️")
                    ProfileDetailRow("School Code", schoolCode, "🔑")
                    ProfileDetailRow("Staff Count", "${staffList.size} Active Members", "👨‍🏫")
                    ProfileDetailRow("Students Count", "${students.size} Enrolled", "🎒")
                    ProfileDetailRow("Batch Season", currentBatchSession, "📅")

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { 
                                newSchoolCodeInput = schoolCode
                                showChangeCodeDialog = true 
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("✏️ Edit Code", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        
                        Button(
                            onClick = { 
                                showSchoolProfileSheet = false
                                showResetPasswordDialog = true 
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("🔑 Reset Pass", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { showSchoolProfileSheet = false },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Close Profile", color = Color.White, fontWeight = FontWeight.Bold)
                    }"""

content = re.sub(pattern, new_block, content)

# 3. Add Change School Code Dialog handler
if "Change School Code Dialog" not in content:
    dialog = """// Change School Code Dialog
        if (showChangeCodeDialog) {
            AlertDialog(
                onDismissRequest = { showChangeCodeDialog = false },
                title = { Text("Change School Code", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Current Code: $schoolCode", fontSize = 12.sp, color = colors.textSecondary)
                        OutlinedTextField(
                            value = newSchoolCodeInput,
                            onValueChange = { newSchoolCodeInput = it },
                            label = { Text("New School Code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val trimmed = newSchoolCodeInput.trim()
                        if (trimmed.isNotEmpty() && schoolRecord != null) {
                            scope.launch {
                                database.schoolDao().deleteSchool(schoolRecord!!)
                                val updated = schoolRecord!!.copy(schoolCode = trimmed)
                                database.schoolDao().insertSchool(updated)
                                schoolRecord = updated
                                showChangeCodeDialog = false
                                showSchoolProfileSheet = false
                            }
                        }
                    }) {
                        Text("Save Code")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showChangeCodeDialog = false }) { Text("Cancel") }
                }
            )
        }

        // Help Dialog"""
    content = content.replace("// Help Dialog", dialog)

with open(path, "w") as f:
    f.write(content)
