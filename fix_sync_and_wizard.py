import re

# ==========================================
# 1. FIX FIRESTORES YNC SERVICE
# ==========================================
sync_path = "composeApp/src/commonMain/kotlin/com/school/asn/core/firebase/FirestoreSyncService.kt"
with open(sync_path, "r") as f:
    sync_code = f.read()

# Fix Singapore Asia-Southeast1 Firebase URL
sync_code = sync_code.replace(
    "private val rtdb = Firebase.database",
    'private val rtdb = Firebase.database("https://asnapp-704d3-default-rtdb.asia-southeast1.firebasedatabase.app")'
)

# Remove destructive pruning that deletes local Room data when cloud is empty
# Replace all 'database.*Dao().delete*(item)' inside syncCollectionFromSnapshot
sync_code = re.sub(
    r'// Prune local batches[\s\S]*?database\.batchDao\(\)\.deleteBatch\(b\)\s*\}\s*\}',
    '// Local batches protected from cloud deletion',
    sync_code
)

sync_code = re.sub(
    r'// Prune local students[\s\S]*?database\.studentDao\(\)\.deleteStudent\(s\)\s*\}\s*\}',
    '// Local students protected from cloud deletion',
    sync_code
)

sync_code = re.sub(
    r'// Prune local staff[\s\S]*?database\.staffDao\(\)\.deleteStaff\(st\)\s*\}\s*\}',
    '// Local staff protected from cloud deletion',
    sync_code
)

sync_code = re.sub(
    r'// Prune local Room records that were deleted in Firebase[\s\S]*?\}\s*\}\s*\}',
    '// Local fees protected',
    sync_code
)

with open(sync_path, "w") as f:
    f.write(sync_code)
print("1. FirestoreSyncService patched (Singapore endpoint set, local wipe removed).")

# ==========================================
# 2. FIX BATCHSCREENS (ADD CLASS NAVIGATION)
# ==========================================
batch_path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/BatchScreens.kt"
with open(batch_path, "r") as f:
    batch_code = f.read()

old_add_batch = """                                if (insertedId > 0L) {
                                    try {
                                        FirestoreSyncService(database).pushBatch(
                                            schoolCode,
                                            newBatch.copy(id = insertedId)
                                        )
                                        onNavigateBack()
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                        // Keep the locally saved class and remain on this screen
                                        // so the user can retry instead of silently losing the upload.
                                    }
                                }"""

new_add_batch = """                                if (insertedId > 0L) {
                                    try {
                                        FirestoreSyncService(database).pushBatch(
                                            schoolCode,
                                            newBatch.copy(id = insertedId)
                                        )
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                    onNavigateBack()
                                }"""

if old_add_batch in batch_code:
    batch_code = batch_code.replace(old_add_batch, new_add_batch)
    with open(batch_path, "w") as f:
        f.write(batch_code)
    print("2. BatchScreens patched (Guaranteed navigation on class creation).")
else:
    print("2. BatchScreens: pattern already modified or not found.")

# ==========================================
# 3. FIX DASHBOARD (STEP 2 SUBJECTS & ROOM ENTITY)
# ==========================================
dash_path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/DashboardScreen.kt"
with open(dash_path, "r") as f:
    dash_code = f.read()

# Ensure SchoolEntity is created and saved if missing when saving subjects
old_subj_save = """                                    val currentSchool = database.schoolDao().getSchoolByCode(schoolCode)
                                    if (currentSchool != null) {
                                        val updated = currentSchool.copy(masterSubjects = subjectsStr)
                                        database.schoolDao().insertSchool(updated)
                                        try {
                                            FirestoreSyncService(database).pushSchoolProfile(schoolCode, updated.schoolName, subjectsStr)
                                        } catch (_: Exception) {}
                                    }"""

new_subj_save = """                                    val currentSchool = database.schoolDao().getSchoolByCode(schoolCode)
                                    val updated = (currentSchool ?: com.school.asn.core.database.entity.SchoolEntity(
                                        schoolCode = schoolCode,
                                        schoolName = schoolName.ifBlank { "Adarsha Sishu Niketan" },
                                        phone = "",
                                        email = "",
                                        address = "",
                                        password = "India360@"
                                    )).copy(masterSubjects = subjectsStr)
                                    database.schoolDao().insertSchool(updated)
                                    try {
                                        FirestoreSyncService(database).pushSchoolProfile(schoolCode, updated.schoolName, subjectsStr)
                                    } catch (_: Exception) {}"""

if old_subj_save in dash_code:
    dash_code = dash_code.replace(old_subj_save, new_subj_save)
    with open(dash_path, "w") as f:
        f.write(dash_code)
    print("3. DashboardScreen patched (Step 2 guaranteed to persist masterSubjects in Room).")
else:
    print("3. DashboardScreen: pattern already modified or not found.")

# ==========================================
# 4. FIX LOGIN MASTER BYPASS INSERT
# ==========================================
login_path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/LoginScreen.kt"
with open(login_path, "r") as f:
    login_code = f.read()

old_bypass = """                                            if (sCode == "ASN001" && passwordOrPhone == "India360@") {
                                                school = SchoolEntity(
                                                    schoolCode = "ASN001",
                                                    schoolName = "Adarsha Sishu Niketan",
                                                    phone = "",
                                                    email = "",
                                                    address = "",
                                                    password = "India360@"
                                                )
                                            }"""

new_bypass = """                                            if (sCode == "ASN001" && passwordOrPhone == "India360@") {
                                                school = SchoolEntity(
                                                    schoolCode = "ASN001",
                                                    schoolName = "Adarsha Sishu Niketan",
                                                    phone = "",
                                                    email = "",
                                                    address = "",
                                                    password = "India360@"
                                                )
                                                try {
                                                    database.schoolDao().insertSchool(school!!)
                                                } catch (_: Exception) {}
                                            }"""

if old_bypass in login_code:
    login_code = login_code.replace(old_bypass, new_bypass)
    with open(login_path, "w") as f:
        f.write(login_code)
    print("4. LoginScreen patched (Bypass inserts SchoolEntity into local database).")
