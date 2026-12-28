# 📱 MR Apk Builder

**MR Apk Builder** is a modern, lightweight Android application built with **Kotlin** and **Jetpack Compose (Material 3)** that enables developers to compile Android `.apk` builds directly in the cloud using **GitHub Actions**.

---

## ✨ Key Features

- 🎨 **Modern Colorful Light UI** — Clean, stylish, and responsive Material 3 interface.
- 📦 **Kotlin `.zip` & `.txt` Support** — Upload a full Android Studio `.zip` project or a structured `.txt` file (`=file name=` ... `=file name end=`).
- ⚡ **Smart Auto-Scaffolding** — Automatically generates missing Gradle & Manifest boilerplate for quick Kotlin Compose prototypes.
- ☁️ **Real-Time Cloud Build Pipeline** — Live progress tracking, build timer, step-by-step GitHub runner logs, and build cancellation.
- 🐛 **Instant Error Logs** — View and copy compiler error logs with one tap.
- 🛠️ **My Apk Manager & Code Editor** — Browse built APKs, edit source files in-app, add new files, rebuild, download to `Downloads/MR_Apk_Builder/`, or install directly.

---

## ⚠️ Terms of Use & Legal Disclaimer (Read Carefully)

By downloading, installing, compiling, or using **MR Apk Builder** (or any APK generated from this repository), you strictly agree to the following terms:

1. **Legitimate & Educational Purpose Only:**  
   This software is developed strictly for **educational purposes, legitimate Android development, testing, and personal productivity**.
2. **Prohibition of Illegal Activities:**  
   You are **strictly prohibited** from using this repository, source code, or any downloaded APK to:
   - Create, compile, distribute, or deploy **malware, spyware, trojans, ransomware, keyloggers, or phishing applications**.
   - Modify, crack, reverse-engineer, repackage, or pirate copyrighted third-party applications.
   - Bypass security systems, steal user data, conduct unauthorized surveillance, or violate any local, national, or international cyber laws (including the Cyber Security laws of Bangladesh or any other jurisdiction).
3. **No Liability:**  
   The developer (**Mahamudur Rahman**) holds **no responsibility or liability** for any misuse, damage, data loss, legal violation, or unlawful action committed by any user using this tool or any APK downloaded/built from this repository. **The user bears 100% legal responsibility** for the code they compile and the APKs they distribute.
4. **Right to Restrict:**  
   Any fork, redistribution, or misuse that promotes illegal or harmful activities is strictly condemned and violates the spirit and terms of this project.

---

## 🔒 Privacy Policy

**MR Apk Builder** respects your privacy and is designed with a **Local-First, Zero-Tracking** architecture:

- **No Personal Data Collection:**  
  The developer does **not** collect, store, track, sell, or transmit your personal information, analytics, crash reports, or source code to any developer-owned server.
- **Local Storage Only:**  
  Your GitHub Personal Access Token (PAT), repository configuration, uploaded source files, and built APKs are stored **strictly locally** inside your device's private app storage (`SharedPreferences` and `filesDir`) and `Downloads/MR_Apk_Builder/` when exported by you.
- **Third-Party API Communication (GitHub):**  
  When you trigger a cloud build, the app communicates **directly** between your device and **GitHub's Official REST API (`api.github.com`)** using your own GitHub credentials and your own designated repository. All cloud builds are governed by [GitHub's Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
- **Permissions Used:**
  - `INTERNET` — Required to communicate with GitHub Actions API and download build artifacts.
  - `REQUEST_INSTALL_PACKAGES` — Used solely when you tap the **Install** button to install your own compiled APK.
- **Data Deletion:**  
  You can delete any saved project directly inside the **My Apk** tab, or uninstall the app to remove all locally stored credentials and files permanently.

---

## 👨‍💻 Developer Information

- **Developer Name:** Mahamudur Rahman  
- **GitHub Profile:** [https://github.com/mahamudurrahman771-creator](https://github.com/mahamudurrahman771-creator)  
- **Project:** MR Apk Builder  

If you find any bugs or want to suggest legitimate improvements, please open an **Issue** in this repository.

---

© 2026 **Mahamudur Rahman**. All Rights Reserved.  
*Use responsibly. Build clean, safe, and legal software.*
