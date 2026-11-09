import re

path = "composeApp/src/commonMain/kotlin/com/school/asn/presentation/screens/LoginScreen.kt"
with open(path, "r") as f:
    content = f.read()

# Define the exact chunk of Compose UI to remove (The OR Divider and Create Admin card)
pattern_to_remove = r"item\s*\{\s*Spacer\(modifier\s*=\s*Modifier\.height\(26\.dp\)\)\s*\}\s*item\s*\{\s*Row\([\s\S]*?item\s*\{\s*RoleSelectionCard\(\s*title\s*=\s*strings\.createAdminTitle,[\s\S]*?onClick\s*=\s*onNavigateRegister\s*\)\s*\}"

# Replace it with an empty string
new_content = re.sub(pattern_to_remove, "", content)

# Write the patched code back to the file
with open(path, "w") as f:
    f.write(new_content)

print("Successfully stripped the 'Create Admin Account' card and OR divider.")
