# UNIVERSAL GAMEPAD — সম্পূর্ণ প্রজেক্ট পরিকল্পনা

**ডকুমেন্টের ধরন:** Product Requirements + Technical Architecture + Development Roadmap  
**প্রজেক্টের নাম:** UNIVERSAL GAMEPAD (working title)  
**মূল প্ল্যাটফর্ম:** Android App + Windows 11 Gaming Agent  
**প্রাথমিক ডিস্ট্রিবিউশন:** GitHub Releases থেকে Windows Installer (.exe) ও Android APK  
**প্রধান লক্ষ্য:** ফোনকে একটি সম্পূর্ণ কাস্টমাইজযোগ্য Universal PC Game Controller-এ রূপান্তর করা।

---

## 1. প্রজেক্টের সারসংক্ষেপ

UNIVERSAL GAMEPAD হবে একটি Android + Windows সফটওয়্যার প্ল্যাটফর্ম। Windows PC-তে গেম চলবে; Android ফোনটি Wi-Fi বা USB tethering-এর মাধ্যমে সেই গেমের Controller হিসেবে কাজ করবে। অ্যাপটি একই সঙ্গে দুই ধরনের Input সমর্থন করবে:

1. **Keyboard/Mouse Emulation:** ফোনের ভার্চুয়াল বাটনে চাপলে Windows-এ নির্দিষ্ট Keyboard বা Mouse Input পাঠানো হবে। যেমন Jump বাটন = Space, Sprint = Shift, Interact = E।
2. **Virtual Gamepad:** ফোনের Analog Stick, D-pad, ABXY, Trigger ও Shoulder Button-কে Windows-এর কাছে একটি Game Controller হিসেবে প্রকাশ করা হবে। XInput-সামঞ্জস্যের জন্য আলাদা Driver/Implementation গবেষণা ও পরীক্ষা করতে হবে।

প্রতিটি গেমের জন্য আলাদা Profile থাকবে। গেম চালু হলে Windows Agent গেম শনাক্ত করে সঠিক Profile ও Controller Layout সক্রিয় করার চেষ্টা করবে। নতুন গেমে Keybinding স্বয়ংক্রিয়ভাবে পাওয়া না গেলে অ্যাপটি Guided Setup Wizard দেখাবে।

**গুরুত্বপূর্ণ বাস্তবতা:** Windows বা সাধারণ গেম-প্রসেস থেকে সব সময় বোঝা যায় না যে Space চাপলে Jump হয়। তাই সব গেমে শতভাগ Automatic Action Detection সম্ভব বলে দাবি করা যাবে না। Config File Parser, Built-in Game Profile Database, User-assisted Key Capture এবং ঐচ্ছিক OCR—এই পদ্ধতিগুলো একত্রে ব্যবহার করতে হবে।

## 2. লক্ষ্য ও পণ্য-নীতি

### 2.1 প্রধান লক্ষ্য

- Android ফোনকে PC Game Controller হিসেবে ব্যবহার করা।
- Keyboard/Mouse এবং Native Gamepad—দুই ধরনের Input Mode রাখা।
- গেমের Keybinding থেকে ফোনে Action Button তৈরি করা।
- ব্যবহারকারীকে Button সরানো, Resize, Opacity, Icon ও Position বদলানোর সুযোগ দেওয়া।
- প্রতি গেমের জন্য পৃথক Layout, Mapping ও Profile সংরক্ষণ করা।
- গেম পরিবর্তন হলে প্রাসঙ্গিক Profile স্বয়ংক্রিয়ভাবে বদলানো।
- Wi-Fi এবং USB tethering-এ Local Connection প্রদান করা।
- GitHub Releases থেকে Windows ও Android Build প্রকাশ এবং Update ব্যবস্থা স্বয়ংক্রিয় করা।
- প্রথম সংস্করণে বিনামূল্যে, Local-first এবং API/Cloud-নির্ভর নয় এমন ভিত্তি তৈরি করা।

### 2.2 নকশাগত নীতি

- **একটি Unified Action System:** `Jump`, `Move`, `Sprint`, `Interact` ইত্যাদি Game Action-কে Keyboard Key, Mouse Action বা Gamepad Button-এর সঙ্গে Mapping করা যাবে।
- **Offline-first:** Internet ছাড়াও একই Local Network-এ ফোন ও PC কাজ করবে। Internet শুধু Release/Update Check-এর জন্য ঐচ্ছিকভাবে লাগবে।
- **User-controlled:** গেম ফোল্ডার, Config File বা OCR বিশ্লেষণের আগে ব্যবহারকারীকে স্পষ্ট নিয়ন্ত্রণ দিতে হবে।
- **No anti-cheat bypass:** Anti-Cheat বা Game Security এড়ানোর ব্যবস্থা তৈরি করা হবে না। কোনো গেম Virtual Input নিষিদ্ধ করলে Compatibility Warning দেখানো হবে।
- **Safe update:** প্রতিটি Software Update Signature/Integrity Check ছাড়া ইনস্টল করা যাবে না।
- **No false automation claims:** যে Keybinding নির্ভরযোগ্যভাবে শনাক্ত হয়নি, সেটিকে “Detected” বলা যাবে না; “Suggested” বা “Needs confirmation” বলতে হবে।

## 3. সমর্থিত প্ল্যাটফর্ম ও প্রাথমিক সীমা

### Windows

- প্রথম লক্ষ্য: Windows 11 x64।
- Windows 10 Compatibility পরে পরীক্ষা করা যেতে পারে।
- Windows Agent, Tray App, Game Detection, Input Engine, Profile Database ও Updater থাকবে।
- প্রথমে User-mode Keyboard/Mouse Input বাস্তবায়ন করে পরীক্ষা করতে হবে। Native Virtual Gamepad-এর জন্য আলাদা Driver Architecture ও Compatibility Phase থাকবে।

### Android

- Android App Kotlin + Jetpack Compose দিয়ে তৈরি করার প্রস্তাব।
- প্রাথমিক Minimum Android Version নির্ধারণের আগে বাস্তব Device/SDK পরীক্ষা করতে হবে; পরিকল্পনার প্রাথমিক লক্ষ্য Android 10+ রাখা যেতে পারে।
- Landscape Controller Mode, Immersive Fullscreen, Haptic Feedback এবং বিভিন্ন Screen Size Support থাকবে।

### ভবিষ্যৎ প্ল্যাটফর্ম

- Linux PC Receiver ভবিষ্যৎ Phase-এ যোগ করা যেতে পারে।
- macOS Support প্রাথমিক Scope-এর বাইরে।

## 4. চারটি রেফারেন্স অ্যাপ থেকে গ্রহণযোগ্য ফিচার

এই প্রকল্পে VirtualGamePad, PadConnect, Monect PC Remote এবং DroidJoy-এর প্রকাশ্য ফিচার ও ব্যবহার-পদ্ধতি থেকে অনুপ্রেরণা নেওয়া হবে। তবে Proprietary অ্যাপের Source Code, Trademark, Logo, Icon বা নিজস্ব UI Asset অনুমতি ছাড়া কপি করা যাবে না। Open-source কোড পুনঃব্যবহার করলে সংশ্লিষ্ট License-এর শর্ত মানতে হবে।

### 4.1 VirtualGamePad-ধরনের ফিচার

- Keyboard/Mouse Input Mode।
- Virtual Gamepad Mode-এর পরিকল্পনা।
- QR Code/Manual IP দিয়ে Connection Setup।
- Connection Diagnostics এবং Latency Status।
- Theme/Color Configuration।
- Polling/Update Interval Tuning—শুধু পরীক্ষায় উপকার প্রমাণিত হলে।
- Haptic Feedback।
- Wi-Fi ও USB tethering সমর্থন।

### 4.2 PadConnect-ধরনের ফিচার

- Xbox-ধাঁচের Controller Layout।
- Dual Analog Sticks, D-pad, ABXY, L3/R3, Shoulder ও Trigger।
- Grid-based Layout Editor।
- Camera Swipe ও Sensitivity Control।
- Layout Import/Export, Rename ও Duplicate।
- Low-latency Local Network Input Transport।
- Windows ও ভবিষ্যতে Linux Receiver।

**Dependency সতর্কতা:** ViGEmBus/ViGEm প্রকল্প Retired/Archived হওয়ায় সেটিকে নতুন প্রকল্পের স্থায়ী Production Dependency করা হবে না। নতুন ও রক্ষণাবেক্ষণযোগ্য Virtual HID/Gamepad পথ গবেষণা করে বেছে নিতে হবে।

### 4.3 Monect PC Remote-ধরনের ফিচার

- Gamepad, Keyboard, Mouse ও Touchpad Mode।
- Custom Gamepad Layout এবং Preset Store-এর ভবিষ্যৎ ব্যবস্থা।
- Gyroscope/Accelerometer Sensor Input।
- Racing Steering Mode।
- PC Volume/Media Control।
- PC Status ও Connection Information।
- File/Remote Utility ফিচার ভবিষ্যৎ ঐচ্ছিক Module হিসেবে বিবেচনা করা যেতে পারে; মূল Gaming Controller নির্ভরযোগ্য হওয়ার আগে এগুলো যোগ করা হবে না।

### 4.4 DroidJoy-ধরনের ফিচার

- XInput/DInput ধারণার ভিত্তিতে Native Gamepad Mode।
- Accelerometer Input।
- Multiple Device/Controller Support-এর ভবিষ্যৎ সম্ভাবনা।
- Button/Axis Configuration।
- Wi-Fi এবং Bluetooth-এর ভবিষ্যৎ Support।

## 5. প্রধান ফিচার তালিকা

### 5.1 Controller Modes

**A. Keyboard/Mouse Mode**

- Virtual Keyboard Button → Windows Key Press/Release।
- Virtual Mouse Button → Left/Right/Middle Click।
- Mouse Drag/Camera Movement।
- Joystick → WASD অথবা Mouse Movement Mapping।
- Hold, Toggle, Tap ও Repeat Mode।
- Key Combination/Modifier Mapping, যেমন Ctrl, Shift, Alt।
- Action Release নিশ্চিত করা, যাতে Key আটকে না থাকে।

**B. Native Gamepad Mode**

- Left/Right Analog Stick।
- D-pad।
- A/B/X/Y Button।
- L1/L2/R1/R2 অথবা LB/LT/RB/RT।
- L3/R3।
- Start/Back/Menu।
- Analog Trigger Value, Deadzone ও Sensitivity।
- XInput-compatible game support লক্ষ্য; বাস্তব Driver Compatibility Test বাধ্যতামূলক।

**C. Hybrid Mode**

- একই Layout-এ Keyboard/Mouse এবং Gamepad Action রাখা যাবে।
- প্রতিটি Action-এর Output Mode স্পষ্টভাবে দেখাতে হবে।
- একই Action-এ একাধিক Output শুধু ব্যবহারকারী সক্রিয় করলে পাঠানো হবে, যাতে Duplicate Input না হয়।

### 5.2 Advanced Layout Editor

প্রতিটি গেমের Layout Editor-এ থাকবে:

- Drag-and-drop Positioning।
- Resize/Scale।
- Opacity/Transparency।
- Color, Icon ও Label Change।
- Button Shape/Corner/Border Configuration।
- Grid, Snap-to-grid, Alignment ও Safe Area।
- Portrait/Landscape Layout, যদিও Gaming-এর প্রধান মোড Landscape।
- Analog Stick Size, Deadzone ও Sensitivity।
- Button Hold/Toggle/Turbo/Repeat Setting।
- Haptic Feedback On/Off ও Intensity—ডিভাইস সমর্থন অনুযায়ী।
- Duplicate, Delete, Undo/Redo ও Reset Layout।
- Layout Import/Export/Share।
- Live Preview এবং Test Mode।
- এক গেমের জন্য একাধিক Layout (যেমন On Foot, Vehicle, Menu)।

### 5.3 Game Profile Manager

প্রতি গেমের Profile-এ থাকবে:

- Game Display Name।
- Executable Path/Process Name।
- Window Title Pattern, প্রয়োজনে।
- Game Launcher/Platform Metadata, যেখানে নির্ভরযোগ্যভাবে পাওয়া যায়।
- Controller Mode: Keyboard/Mouse, Gamepad বা Hybrid।
- Action-to-Input Mapping।
- সংশ্লিষ্ট Layout(s)।
- Sensitivity/Deadzone/Camera Setting।
- Keybinding Source: Database, Config Parser, OCR বা User-confirmed।
- Profile Version এবং Last Verified Date।
- Backup, Import, Export, Duplicate ও Reset।

### 5.4 Automatic Game Detection

Windows Agent সক্রিয় Foreground Window/Process শনাক্ত করে গেম পরিবর্তন বুঝতে চেষ্টা করবে। Process Name, Executable Path এবং Window Metadata ব্যবহার করা যাবে।

- গেম চালু হলে সংশ্লিষ্ট Profile খোঁজা।
- Profile পাওয়া গেলে সেটি সক্রিয় করার আগে Status দেখানো।
- একাধিক Match হলে ব্যবহারকারীকে বেছে নিতে বলা।
- গেম বন্ধ হলে Default/No Game Mode-এ ফেরত যাওয়া।
- Fullscreen Game, Launcher এবং Child Process-এর ক্ষেত্রে আলাদা পরীক্ষা।
- Process Detection ব্যর্থ হলে Manual Game Selection।

### 5.5 Automatic Keybinding Detection — মূল বৈশিষ্ট্য

**প্রথম উৎস: Built-in Game Profile Database**

- পরিচিত গেমের যাচাই করা Action/Key Mapping রাখা হবে।
- Profile-এর Game Version/Config Version সংরক্ষণ করা হবে।
- ভুল/পুরোনো Mapping শনাক্ত হলে “Needs Verification” দেখাতে হবে।

**দ্বিতীয় উৎস: Game Config Scanner**

- পরিচিত Game Config File-এর জন্য Parser তৈরি করা।
- User-selected Game Folder বা Config Folder-এর মধ্যেই অনুসন্ধান সীমাবদ্ধ রাখা।
- পরিচিত ফরম্যাট (JSON, INI, XML, Text বা Game-specific Format) অনুযায়ী Parser।
- Config-এ `Jump = Space` পাওয়া গেলে `Jump` Action হিসেবে শনাক্ত করা।
- Config-এ Action Name না থাকলে অনুমান করে Action নাম তৈরি না করা।
- Config পড়া সম্ভব না হলে ব্যবহারকারীকে জানানো।

**তৃতীয় উৎস: Guided Key Capture Wizard**

- ব্যবহারকারী গেমের নাম/Process নির্বাচন করবে।
- Wizard-এ `Jump`, `Sprint`, `Interact`, `Reload`, `Move Forward` ইত্যাদি Action দেখাবে।
- ব্যবহারকারী PC Keyboard-এ সংশ্লিষ্ট Key চাপবে অথবা Key Capture Control ব্যবহার করবে।
- অ্যাপটি Mapping সংরক্ষণ করবে এবং ফোনে সংশ্লিষ্ট বাটন তৈরি করবে।
- প্রতিটি Mapping ব্যবহারকারী Confirm/Change করতে পারবে।

**চতুর্থ উৎস: Optional OCR/Visual Assist**

- ব্যবহারকারী নিজে গেমের Controls/Settings Screen খুলে Scan শুরু করবে।
- OCR Text থেকে Keybinding Suggestion তৈরি হবে।
- OCR ফলাফল Confirm না করা পর্যন্ত সক্রিয় Mapping হবে না।
- Screen Capture Local Processing-এ সীমাবদ্ধ রাখতে হবে; ব্যবহারকারী অনুমতি না দিলে কোনো Image Upload নয়।

**গুরুত্বপূর্ণ সীমা:** সাধারণভাবে Windows শুধু Key Press শনাক্ত করে; গেমের ভিতরের Action Meaning জানে না। তাই সব অজানা গেমে সম্পূর্ণ স্বয়ংক্রিয় Action Detection বাস্তবসম্মত নয়। এই চারটি উৎস একত্রে ব্যবহার করাই নির্ভরযোগ্য নকশা।

### 5.6 Sensor & Advanced Input

- Gyroscope।
- Accelerometer।
- Steering Tilt।
- Camera/Aim Motion Mapping।
- Sensor Calibration।
- Sensitivity, Smoothing এবং Deadzone।
- Sensor Mode On/Off।
- Sensor Battery/Performance Impact পরীক্ষা।

### 5.7 PC Remote Utility Features

প্রাথমিক Gaming Release-এর পর ঐচ্ছিকভাবে যোগ করা যেতে পারে:

- PC Touchpad/Mouse Mode।
- Media Play/Pause/Next/Previous।
- PC Volume Control।
- Keyboard Remote Mode।
- Connection/PC Status।
- Multiple Phone Pairing—প্রথমে এক ফোন, পরে একাধিক।

## 6. UI/UX পরিকল্পনা

### 6.1 Android Navigation

প্রধান Navigation:

1. **Connect:** PC Pairing, QR Scan, Device List, Connection Status।
2. **Controller:** বর্তমান Active Layout এবং Live Controls।
3. **Games:** Game Library, Game Profiles, Auto Detection Status।
4. **Layout Editor:** Button Add/Move/Resize/Map/Preview।
5. **Settings:** Connection, Input Mode, Haptics, Updates, Privacy, About।

### 6.2 Android Visual Design

- Modern Dark Gaming Theme, তবে Light Theme ঐচ্ছিক।
- High-contrast readable labels।
- Blue/Cyan/Purple Accent ব্যবহার করা যেতে পারে; রঙের পাশাপাশি Icon/Label দিয়ে Status বোঝাতে হবে।
- বড় Touch Target, ফোনের Screen Edge/Notch Safe Area রক্ষা।
- Landscape Fullscreen Controller।
- Edit Mode এবং Play Mode স্পষ্টভাবে আলাদা।
- Live Latency/Connection Indicator, কিন্তু Controller Button-এর জায়গা নষ্ট করবে না।
- Accessibility: বাটনের লেবেল, Contrast ও Haptic Off করার সুযোগ।

### 6.3 Windows Dashboard

- Connection Status / Paired Devices।
- Active Game ও Active Profile।
- Controller Mode।
- Input Test Panel।
- Keybinding Detection Result/Source।
- Latency/Packet Loss।
- Driver/Device Status।
- Update Status।
- Logs/Diagnostics Export।
- System Tray থেকে Start/Stop/Settings/Exit।

## 7. Technical Architecture

### 7.1 Components

**Android Client**

- UI/Controller Rendering।
- Touch & Sensor Input Capture।
- Layout/Profile Editor।
- Local Profile Cache।
- Secure Pairing।
- Network Input Sender।
- Release Update Checker।

**Windows Gaming Agent**

- Background Service/Tray App।
- Device Pairing & Network Receiver।
- Input State Processor।
- Keyboard/Mouse Input Backend।
- Virtual Gamepad Backend।
- Game Process Detector।
- Config Scanner/Parsers।
- Profile Manager।
- Windows Updater।
- Diagnostics & Logging।

**Shared Core/Protocol**

- Versioned Message Schema।
- Action/Binding Data Model।
- Profile Validation।
- Input State Representation।
- Protocol Version Negotiation।
- Compatibility Handling।

### 7.2 প্রস্তাবিত Technology Stack

| Module | Proposed Technology |
|---|---|
| Android UI | Kotlin + Jetpack Compose |
| Android Input | Kotlin, Android Motion/Sensor APIs |
| Windows Agent/Core | Rust |
| Windows Dashboard | Tauri 2 + Web UI অথবা Native UI; Prototype-এ যাচাই করে চূড়ান্ত |
| Windows Keyboard/Mouse | Win32 SendInput API |
| Game Detection | Windows Process/Window APIs |
| Profile Storage | SQLite + Versioned JSON Export |
| Network | Local Discovery + Encrypted Control Channel + Low-latency Input Transport |
| CI/CD | GitHub Actions |
| Windows Packaging/Updater | Tauri v2 NSIS Installer + Tauri Updater, যদি Windows Shell Tauri হয় |
| Android Build | Gradle Release APK |

Technology Finalization Prototype Phase-এ হবে। Tauri বেছে নিলে updater/packaging সুবিধা ব্যবহার করা যাবে; Windows Agent-এর Input Engine Rust Native Module হিসেবে আলাদা রাখা উচিত।

### 7.3 Network Protocol

- একই LAN-এ PC Discovery।
- QR Pairing: PC-এর Device Identity/Pairing Challenge ফোনে Scan করা।
- Manual IP/Port Fallback।
- Setup/Profile/Control Message-এর জন্য Reliable Channel।
- High-frequency Input State-এর জন্য Low-latency Channel।
- Message-এ Protocol Version, Device ID, Sequence Number ও Session ID।
- Standard TLS/সমর্থিত Secure Transport ব্যবহার; নিজস্ব Crypto Algorithm বানানো যাবে না।
- Replay/Old Packet Protection।
- Network Disconnect হলে সব Keyboard/Mouse/Gamepad State Release/Neutral করতে হবে।
- Keepalive, Reconnect, Timeout ও Packet Loss Handling।
- Wi-Fi এবং USB Tethering প্রথম লক্ষ্য; Bluetooth ভবিষ্যৎ Phase।

### 7.4 Input Engine

একটি Input Abstraction Layer থাকবে। UI Button সরাসরি Windows Key পাঠাবে না; এটি প্রথমে একটি Logical Action পাঠাবে। Profile Mapping ঠিক করবে কোন Output তৈরি হবে।

উদাহরণ:

`Mobile Button: Jump → Logical Action: JUMP → Output: Keyboard Space`

অথবা

`Mobile Button: Jump → Logical Action: JUMP → Output: Gamepad A`

একই Action-এর Output Game/Mode অনুযায়ী আলাদা হতে পারবে।

**Keyboard/Mouse:** Windows SendInput API ব্যবহার করে Press এবং Release পাঠানো হবে। Key Release নিশ্চিত করতে হবে; App Crash/Disconnect হলে stuck key প্রতিরোধের ব্যবস্থা থাকবে। সাধারণ User-mode Input প্রথম সংস্করণে অগ্রাধিকার পাবে।

**Virtual Gamepad:** Windows Virtual HID/Controller Driver পথ গবেষণা করে নির্বাচন করতে হবে। Microsoft VHF/Windows Driver Framework-এর সম্ভাবনা বিশ্লেষণ করতে হবে, কিন্তু VHF ব্যবহার করলেই XInput compatibility নিশ্চিত—এমন ধরে নেওয়া যাবে না। Signed Driver, Windows Version, XInput Test এবং Anti-Cheat Compatibility পৃথকভাবে যাচাই করতে হবে। Retired ViGEmBus-কে স্থায়ী Production Dependency করা যাবে না।

## 8. Game Profile Data Model

প্রতিটি Profile-এ নিচের তথ্য থাকবে:

- `profile_id`
- `game_name`
- `process_names[]`
- `executable_paths[]` (প্রয়োজনে User-selected)
- `profile_version`
- `game_version` (যদি জানা যায়)
- `input_mode`
- `actions[]`
- `bindings[]`
- `layout_id`
- `sensitivity`
- `deadzone`
- `detection_source`
- `last_verified_at`
- `created_at` / `updated_at`

একটি Action-এর উদাহরণ:

- Action: `JUMP`
- Display Name: `Jump`
- Default Keyboard Binding: `SPACE`
- Optional Gamepad Binding: `A`
- Mobile Control Type: `BUTTON`
- User Editable: `true`

Profile-এ Schema Version রাখতে হবে, যাতে ভবিষ্যৎ App Update-এ পুরোনো Profile Migration করা যায়।

## 9. Repository / Project Structure (প্রস্তাবিত)

```text
universal-gamepad/
├─ apps/
│  ├─ android/                 # Kotlin Android application
│  └─ windows/                 # Tauri dashboard / Windows shell
├─ crates/
│  ├─ core/                    # Shared actions, mappings, validation
│  ├─ protocol/                # Versioned network protocol
│  ├─ windows-agent/           # Background agent and process detection
│  ├─ input-keyboard/          # Keyboard/mouse backend
│  ├─ input-gamepad/           # Virtual gamepad integration
│  └─ profile-store/           # SQLite/profile management
├─ game-profiles/
│  ├─ schema/
│  └─ built-in/
├─ docs/
│  ├─ architecture/
│  ├─ user-guide/
│  ├─ security/
│  └─ release-process/
├─ tests/
│  ├─ protocol/
│  ├─ input/
│  ├─ profiles/
│  └─ e2e/
├─ .github/
│  └─ workflows/
│     ├─ ci.yml
│     └─ release.yml
├─ CHANGELOG.md
├─ README.md
├─ LICENSE
└─ VERSION
```

এই Structure প্রস্তাবিত; বাস্তব Framework/Build System অনুযায়ী পরিবর্তন করা যাবে।

## 10. GitHub Releases — Windows EXE + Android APK Build/Publish

**এটি বাধ্যতামূলক Product Requirement।** প্রতিটি Stable Release-এ GitHub Actions স্বয়ংক্রিয়ভাবে Windows Installer এবং Android APK Build করবে এবং একই GitHub Release-এ প্রকাশ করবে। Release তৈরির জন্য ব্যবহারকারীকে হাতে আলাদা Windows/Android Build করতে হবে না।

### 10.1 Release Trigger

- Version Tag Format: `vMAJOR.MINOR.PATCH` — উদাহরণ `v1.0.0`।
- `v*` Tag Push বা অনুমোদিত Release Workflow Trigger হলে Build Pipeline শুরু হবে।
- Pull Request/Push-এ আলাদা CI Workflow Unit Test, Lint, Build Check চালাবে; Release তৈরি করবে না।
- Release Workflow প্রথমে Tag/Version Validation করবে।

### 10.2 GitHub Actions Build Jobs

**Job A — Android Build**

- Ubuntu Runner ব্যবহার করে Gradle Release Build।
- Release APK তৈরি।
- Android Keystore দিয়ে APK Sign।
- APK Signature/Package ID/VersionCode Validate।
- SHA-256 Checksum তৈরি।
- Artifact Upload-এর জন্য প্রস্তুত।

**Job B — Windows Build**

- Windows Runner ব্যবহার করে Windows x64 Build।
- Windows Installer হিসেবে NSIS Setup `.exe` তৈরি।
- Tauri Updater Bundle ও Signature তৈরি (Tauri v2 নির্বাচিত হলে)।
- প্রয়োজন হলে `.msi` অতিরিক্ত Asset হিসেবে প্রকাশ করা যেতে পারে; প্রধান User Download হবে `.exe`।
- Windows Artifact-এর Checksum তৈরি।

**Job C — Release Assembly**

- Android ও Windows Build সফল না হলে Stable Release Publish করা যাবে না।
- Release Notes/Changelog প্রস্তুত।
- GitHub Release Draft তৈরি বা Release Assets Upload।
- সব Artifact ও Manifest যাচাই করার পর Release Publish।

### 10.3 প্রতিটি GitHub Release-এ থাকা উচিত

উদাহরণ `v1.0.0` Release Assets:

- `UniversalGamepad-Windows-x64-Setup.exe`
- `UniversalGamepad-Android-universal.apk`
- `windows-latest.json` (Tauri updater manifest)
- `android-update.json` (Android update metadata)
- `SHA256SUMS.txt`
- `CHANGELOG-v1.0.0.md`
- প্রয়োজনীয় updater signature file (`.sig`) ও updater bundle।

GitHub Release-ই Windows Installer ও Android APK-এর প্রধান Official Download Source হবে। Release Notes-এ নতুন Feature, Bug Fix, Breaking Change, Known Issue এবং Minimum OS Requirement থাকবে।

### 10.4 Versioning Policy

- Windows ও Android-এর User-facing Version একই SemVer হবে, যেমন `1.2.0`।
- Android-এর `versionCode` অবশ্যই প্রতিটি Release-এ আগের চেয়ে বেশি হবে।
- Android `applicationId/packageName` স্থায়ী রাখতে হবে।
- Windows App Identifier/Updater Identity স্থায়ী রাখতে হবে।
- Release Tag, App Version, Changelog এবং Update Manifest-এর Version মিলতে হবে।
- একই Tag-এর Release Artifact পুনরায় নীরবে বদলানো যাবে না; ভুল হলে নতুন Patch Version প্রকাশ করতে হবে।

## 11. Automatic Update System — Windows ও Android

**লক্ষ্য:** নতুন GitHub Release প্রকাশ হলেই Windows App ও Android App উভয়ই নতুন Version সম্পর্কে জানতে পারবে। Update Check, Download ও Install Flow দুই প্ল্যাটফর্মে আলাদা হবে, কারণ Operating System-এর নিরাপত্তা নিয়ম আলাদা।

### 11.1 Windows Auto Update

যদি Windows UI Tauri 2 ব্যবহার করে, তবে Tauri Updater Plugin ব্যবহার করা হবে।

- App Startup-এ Update Check।
- সেটিংসে Manual Check Now।
- Online থাকলে নির্দিষ্ট Interval-এ Background Check।
- নতুন Version থাকলে Version Number, Release Notes ও Download Size দেখানো।
- Update Artifact-এর Cryptographic Signature যাচাই।
- User Setting অনুযায়ী Download/Install; Default হিসেবে Notify + Confirm রাখা নিরাপদ।
- Installer Install হওয়ার পর App Restart Prompt।
- Update ব্যর্থ হলে বর্তমান App Version অক্ষত রাখা এবং Error Log দেখানো।
- GitHub Release Manifest/HTTPS Endpoint ব্যবহার।

**Tauri Updater Security:**

- Updater Public Key App Configuration-এ থাকবে।
- Updater Private Signing Key GitHub Actions Encrypted Secret-এ থাকবে; Repository-তে কখনো Commit করা যাবে না।
- Private Key-এর Offline Backup রাখতে হবে; Key হারালে আগের ইনস্টল করা App-এ ভবিষ্যৎ Signed Update প্রকাশ বাধাগ্রস্ত হতে পারে।
- Release Artifact-এর Signature ও Manifest দুটোই Validate করতে হবে।
- HTTPS বাধ্যতামূলক; Insecure Transport ব্যবহার করা যাবে না।

### 11.2 Android APK Auto Update

Android App নিজে GitHub Latest Release বা `android-update.json` Check করবে।

- App Startup/দৈনিক বা User-configured Interval-এ Update Check।
- Current `versionCode` বনাম Latest `versionCode` তুলনা।
- নতুন Version থাকলে Release Notes, Size ও Version দেখানো।
- APK HTTPS দিয়ে Download।
- Download শেষে SHA-256 Checksum যাচাই।
- APK-এর Signing Certificate/Package Identity বর্তমান ইনস্টল করা App-এর সঙ্গে মিলছে কি না Android Package Manager দিয়ে যাচাই।
- নিরাপদ Update UI থেকে Android Installer/PackageInstaller Flow শুরু।
- প্রয়োজনে ব্যবহারকারীকে এই App-এর জন্য “Install unknown apps” অনুমতি দিতে Android Settings-এ যেতে হবে।
- Installer Screen-এ ব্যবহারকারী Update Confirm করবে।
- Install Success/Failure Result App-এ দেখাতে হবে।

**Android Auto Update-এর বাধ্যতামূলক সীমা:** GitHub Release থেকে APK স্বয়ংক্রিয়ভাবে Build, Publish, Check ও Download করা যাবে। কিন্তু সাধারণ Android অ্যাপ অন্য একটি App-এর মতো নীরবে নিজের APK Install করতে পারে না। Android-এর সাধারণ `PackageInstaller` Flow-তে User Intervention লাগতে পারে। Device Owner/Managed Device-এর বিশেষ অবস্থা আলাদা; এই প্রজেক্ট সেই Privilege ধরে নেবে না। তাই Android-এ “Automatic Update” মানে: স্বয়ংক্রিয় Update Check + স্বয়ংক্রিয় Download (ব্যবহারকারীর সেটিং অনুযায়ী) + Install Confirmation Prompt। ব্যবহারকারীকে শেষ Install Confirmation দিতে হবে।

### 11.3 Android Signing — কখনো পরিবর্তন করা যাবে না

- প্রথম Release-এর আগে Production Keystore তৈরি করতে হবে।
- একই `applicationId` এবং একই Signing Certificate দিয়ে ভবিষ্যৎ সব APK Sign করতে হবে।
- Keystore Password/Key Alias GitHub Actions Secrets-এ রাখতে হবে।
- Keystore-এর নিরাপদ Offline Backup রাখতে হবে।
- Keystore হারালে বা Signing Certificate বদলে গেলে আগের ইনস্টল করা অ্যাপকে সাধারণ Update হিসেবে আপগ্রেড করা সম্ভব নাও হতে পারে; নতুন Package Name লাগতে পারে।
- `versionCode` সব সময় বৃদ্ধি করতে হবে।

### 11.4 Update Manifest Design

আলাদা Manifest রাখার প্রস্তাব:

**`windows-latest.json`**

- `version`
- `notes`
- `pub_date`
- `platforms.windows-x86_64.url`
- `platforms.windows-x86_64.signature`

এই Format Tauri Updater-এর নির্ধারিত Schema-এর সঙ্গে মেলাতে হবে। Tauri যে updater bundle ও `.sig` চায়, সেগুলো GitHub Release-এ থাকবে।

**`android-update.json`**

- `versionName`
- `versionCode`
- `minSupportedVersionCode`
- `apkUrl`
- `sha256`
- `packageName`
- `releaseNotes`
- `publishedAt`
- `mandatory` (শুধু জরুরি/সামঞ্জস্য-সম্পর্কিত Update-এর জন্য, তবে User Notice বাদ দিয়ে জোরপূর্বক Install নয়)

দুই Manifest একই GitHub Release Workflow থেকে তৈরি হবে, যাতে Windows/Android Version আলাদা হয়ে না যায়।

### 11.5 Update Channels

- **Stable:** সাধারণ ব্যবহারকারীদের জন্য যাচাই করা Release।
- **Beta/Preview:** স্বেচ্ছায় পরীক্ষায় অংশ নেওয়া ব্যবহারকারীদের জন্য আলাদা Channel।
- Default Channel হবে Stable।
- Beta Update Stable ইনস্টলের ওপর স্বয়ংক্রিয়ভাবে চাপিয়ে দেওয়া যাবে না; Channel Switch ব্যবহারকারীর নিয়ন্ত্রণে থাকবে।

## 12. GitHub Actions Secrets ও Security

প্রস্তাবিত Secrets (নাম প্রকৃত Workflow-এ নির্ধারিত হবে):

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`
- `TAURI_SIGNING_PRIVATE_KEY`
- `TAURI_SIGNING_PRIVATE_KEY_PASSWORD`

নিয়ম:

- Secret কখনো Log/Console-এ Print করা যাবে না।
- Pull Request from Fork-এ Release Secrets ব্যবহার করা যাবে না।
- Workflow Permission Minimum Required রাখতে হবে।
- Release Job শুধু Protected Tag/Trusted Branch থেকে চলবে।
- GitHub `GITHUB_TOKEN` শুধু প্রয়োজনীয় Contents Permission পাবে।
- Signing Keys Repository, APK, Installer বা Public Artifact-এর মধ্যে রাখা যাবে না।
- Dependency Version Pin/Update এবং Vulnerability Scan চালাতে হবে।
- Release Asset-এর SHA-256 প্রকাশ করতে হবে।

## 13. Privacy, Security ও Compatibility

- Local-first: Controller Input সরাসরি Local Network-এ যাবে।
- কোনো Keylogging নয়: শুধু App-এর অনুমোদিত Mapping অনুযায়ী Button Press পাঠানো হবে।
- Background-এ সব Keyboard Input সংগ্রহ করা যাবে না।
- Game Config Scanner কেবল User-selected Game/Config Location-এ কাজ করবে।
- OCR/Screen Capture User-triggered এবং Local হবে।
- Pairing Token, Session Data ও Update Metadata সুরক্ষিত রাখতে হবে।
- Disconnect/Crash/Timeout হলে সমস্ত Held Key/Button Release করতে হবে।
- Input Engine-এর Emergency Stop/Disable Shortcut থাকবে।
- Windows Agent-এর Admin Permission শুধু প্রয়োজনীয় Driver Setup-এর সময়; সাধারণ Keyboard/Mouse Mode-এ Admin লাগবে না—এটি Test করে নিশ্চিত করতে হবে।
- Anti-Cheat Bypass, Game Memory Modification, Process Injection বা Security Evasion Scope-এর বাইরে।
- Driver Install করার আগে Publisher/Signature/Compatibility যাচাই করতে হবে।
- Diagnostics Export করার আগে User Preview/Consent নিতে হবে।

## 14. Performance & Quality Requirements

প্রথমে বাস্তব পরীক্ষার মাধ্যমে Target নির্ধারণ করতে হবে; অনুমানভিত্তিক Latency Promise করা যাবে না।

- সাধারণ LAN-এ Stable Input Delivery।
- Wi-Fi Packet Loss ও Reconnect Test।
- Key Press/Release-এর সঠিক জোড়া নিশ্চিত করা।
- Disconnect হলে Stuck Key/Axis শূন্যে ফিরিয়ে আনা।
- Controller UI-তে Frame Drop পর্যবেক্ষণ।
- Background Battery Usage মাপা।
- Device Rotation/Screen Sleep/Incoming Call-এর পর Recovery Test।
- Game Alt-Tab/Fullscreen/Resolution Change-এর পর Profile State Test।
- 1, 2 বা ভবিষ্যৎ Multi-device Input-এর Race Condition Test।
- Installer/Updater failure recovery test।

## 15. Testing Plan

### Unit Tests

- Action Mapping।
- Profile Schema Validation।
- Key Press/Release State।
- Game Config Parser।
- Manifest Version Comparison।
- Update Signature/Checksum Validation।

### Integration Tests

- Android ↔ Windows Pairing।
- Wi-Fi Input Transport।
- USB Tethering।
- Keyboard/Mouse Backend।
- Native Gamepad Backend।
- Auto Game Profile Switching।
- APK Update Download/Install Handoff।
- Windows Updater।

### Manual Game Tests

- Browser/Keyboard-control Game: Keyboard Mapping পরীক্ষা।
- Gamepad-supported PC Game: Native Gamepad পরীক্ষা।
- Racing Game: Steering/Trigger পরীক্ষা।
- Open-world Game: On-foot/Vehicle আলাদা Layout পরীক্ষা।
- Emulator Game: Emulator-এর নিজস্ব Mapping/Compatibility যাচাই; Emulator নিয়ম ভাঙা যাবে না।

### Release Acceptance Checklist

- [ ] Android APK Release Build সফল।
- [ ] Windows x64 Installer Build সফল।
- [ ] উভয় Artifact সঠিকভাবে Sign করা।
- [ ] Android VersionCode আগের চেয়ে বেশি।
- [ ] Android Package ID একই।
- [ ] Windows Updater Manifest ও Signature Valid।
- [ ] Android Update Manifest ও SHA-256 Valid।
- [ ] GitHub Release-এ সব Asset আছে।
- [ ] Installed Windows App Update শনাক্ত ও ইনস্টল করতে পারে।
- [ ] Installed Android App নতুন APK শনাক্ত, Download ও Installer Prompt দেখাতে পারে।
- [ ] পুরোনো Profile Update-এর পরও অক্ষত থাকে।
- [ ] Release Notes/Changelog সম্পূর্ণ।
- [ ] কোনো Secret/Signing Key Artifact বা Log-এ নেই।

## 16. Development Roadmap ও Phase Gates

### Phase 0 — Foundation & Architecture

- Repository Setup।
- License Selection।
- CI Workflow।
- Shared Data Model।
- Protocol Draft।
- Basic Design System।
- Threat Model/Privacy Model।

**Gate:** Architecture, build tooling ও test pipeline কাজ করতে হবে।

### Phase 1 — Secure Connection

- Android Pairing Screen।
- Windows Agent।
- QR/Manual Pairing।
- Wi-Fi Connection।
- USB Tethering।
- Connection Status/Diagnostics।

**Gate:** ফোন ও PC স্থিতিশীলভাবে Pair/Disconnect/Reconnect করতে পারবে।

### Phase 2 — Keyboard/Mouse Input MVP

- Button → Logical Action → Key Mapping।
- Press/Release Handling।
- Mouse Click/Movement।
- WASD/Space/Shift/E ধরনের Mapping।
- Emergency Stop।

**Gate:** একটি সাধারণ Keyboard-controlled PC/Browser Game-এ ফোনের বাটন নির্ভরযোগ্যভাবে Input পাঠাবে।

### Phase 3 — Layout Editor

- Drag/Resize/Opacity/Icon।
- D-pad/Joystick/Button।
- Save/Load Layout।
- Landscape Fullscreen।
- Import/Export।

**Gate:** ব্যবহারকারী নিজের Layout তৈরি, সম্পাদনা ও পুনরায় লোড করতে পারবে।

### Phase 4 — Profiles & Game Detection

- Game Library।
- Process/Window Detection।
- Per-game Profile।
- Auto Profile Switch।
- Profile Versioning।

**Gate:** দুই বা ততোধিক Game Profile-এর মধ্যে সঠিকভাবে Switching হবে।

### Phase 5 — Automatic Keybinding System

- Built-in Profile Database।
- Config Scanner/Parser Framework।
- Guided Key Capture Wizard।
- Optional Local OCR Assist।
- Detection Confidence/Source Indicator।

**Gate:** পরিচিত Config Format থেকে Mapping শনাক্ত হবে; অপরিচিত গেমে Wizard দিয়ে Mapping তৈরি করা যাবে।

### Phase 6 — Native Virtual Gamepad

- Virtual HID/Driver Feasibility।
- Driver Signing/Installation Plan।
- Analog Axis/Trigger।
- XInput Compatibility Testing।
- Disconnect Safety।

**Gate:** নির্বাচিত Supported Games-এ Controller Device সঠিকভাবে শনাক্ত হবে। Driver ও Compatibility যাচাই ছাড়া Feature Stable ঘোষণা করা যাবে না।

### Phase 7 — Sensors & Advanced Features

- Gyroscope/Accelerometer।
- Racing Steering।
- Camera/Aim Mapping।
- Haptics।
- Multiple Controller Profiles/Layouts।

### Phase 8 — Community/Convenience Features

- Profile Library।
- Layout Share/Import/Export।
- Profile Backup।
- Optional Cloud Sync (শুধু প্রয়োজন হলে; Privacy Review-এর পর)।

### Phase 9 — Release & Auto Update

- Windows NSIS `.exe` Installer।
- Android Signed APK।
- GitHub Actions Tag-triggered Pipeline।
- GitHub Releases Assets।
- Windows Tauri Updater Signature।
- Android Update Checker/Download/Install Prompt।
- Stable/Beta Channels।
- Release QA Checklist।

**Gate:** একটি নতুন Version Tag দিলে CI স্বয়ংক্রিয়ভাবে Windows ও Android Build, Sign, Test ও GitHub Release-এ প্রকাশ করবে; পুরোনো Windows/Android ইনস্টলেশন নতুন Version শনাক্ত করতে পারবে। Android Install-এর শেষ Confirmation ব্যবহারকারী দেবে।

### Phase 10 — Stability & Maintenance

- Crash/Diagnostics।
- Compatibility Matrix।
- Dependency Updates।
- Performance Regression Tests।
- Security Review।
- Documentation/Support Guide।

## 17. Definition of Done

কোনো Phase “Complete” বলা যাবে না যতক্ষণ না:

1. কোড বাস্তবে Implement হয়েছে।
2. সংশ্লিষ্ট Unit/Integration Test পাস করেছে।
3. অন্তত একটি বাস্তব Android Device এবং Windows 11 PC-তে যাচাই হয়েছে (যেখানে Hardware দরকার)।
4. Error Handling ও Disconnect Recovery পরীক্ষা হয়েছে।
5. Documentation আপডেট হয়েছে।
6. UI-তে Fake Button/Placeholder দিয়ে বাস্তব Feature সম্পূর্ণ বলে দেখানো হয়নি।
7. Known Limitations নথিভুক্ত হয়েছে।
8. Build Artifact পুনরুৎপাদনযোগ্যভাবে তৈরি হয়েছে।

কোনো Feature অসম্পূর্ণ থাকলে সেটিকে `Planned`, `Prototype`, `Experimental` বা `Blocked` হিসেবে চিহ্নিত করতে হবে; `Complete` বলা যাবে না।

## 18. Coding Agent-এর কাজের নিয়ম

- পুরো Repository আগে পর্যালোচনা না করে বিদ্যমান কোড মুছে/বদলে ফেলা যাবে না।
- কাজ Phase অনুযায়ী ছোট, যাচাইযোগ্য Commit-এ করতে হবে।
- Build/Tests চালানো ছাড়া কাজ সম্পূর্ণ দাবি করা যাবে না।
- Source Code-এ TODO থাকলে সেটিকে Implemented হিসেবে রিপোর্ট করা যাবে না।
- Proprietary App-এর Code/Assets কপি করা যাবে না।
- Open-source Code ব্যবহার করলে License ও Attribution বাধ্যতামূলকভাবে যাচাই করতে হবে।
- Windows ও Android Release Build দুটোই CI-তে যাচাই করতে হবে।
- Auto Update-এর জন্য Private Signing Keys কখনো Repository-তে রাখা যাবে না।
- কোনো Phase শেষে Changed Files, Tests, Build Result, Known Issues ও Remaining Work রিপোর্ট দিতে হবে।
- User Approval ছাড়া PC-তে Driver Install, Admin-Level Action বা অপ্রত্যাশিত System Change করা যাবে না।

## 19. প্রথম MVP-এর সুনির্দিষ্ট Scope

প্রথম ব্যবহারযোগ্য সংস্করণে সব Advanced Feature শেষ করার চেষ্টা করা হবে না। MVP-তে অবশ্যই থাকবে:

1. Android App + Windows Agent।
2. QR/Manual Pairing।
3. Wi-Fi ও USB Tethering।
4. Keyboard/Mouse Mode।
5. Customizable On-screen Button/Joystick।
6. Drag/Resize/Opacity/Save Layout।
7. Manual Game Profile।
8. Per-game Profile Switching-এর প্রাথমিক সংস্করণ।
9. Key Capture Wizard: Jump=Space ইত্যাদি।
10. GitHub Actions থেকে Windows `.exe` এবং Android Signed APK Release।
11. Windows Signed Auto Updater।
12. Android Update Check + APK Download + User-confirmed Install Flow।

Native Gamepad Driver, OCR, Sensor Steering, Community Store এবং Multi-device Support MVP-এর পরের Phase-এ থাকবে।

## 20. Release Workflow — বাস্তব অপারেশন

Developer-এর Release Process হবে:

1. `CHANGELOG.md` আপডেট ও Version Bump।
2. সব Test/Build Check পাস।
3. `vX.Y.Z` Tag তৈরি ও Push।
4. GitHub Actions Android APK Build ও Sign করবে।
5. GitHub Actions Windows Installer ও Signed Updater Artifact Build করবে।
6. Update Manifest, SHA-256 ও Release Notes তৈরি হবে।
7. সব Assets GitHub Release Draft-এ Upload হবে।
8. CI Artifact/Manifest যাচাই করবে।
9. সব Check Pass হলে Release Publish হবে।
10. Windows App নতুন Manifest দেখে Signed Update Offer করবে।
11. Android App নতুন Version দেখে APK Download করবে এবং Android Installer-এর Confirmation Screen দেখাবে।

**অর্থাৎ একটি Release Tag থেকেই দুই প্ল্যাটফর্মের Build/Publish চালু হবে।** কোনো একটি Platform Build ব্যর্থ হলে Stable Release-কে সফল বলা যাবে না।

## 21. Known Risks & Mitigation

| Risk | Mitigation |
|---|---|
| সব গেমের Keybinding অটো-ডিটেক্ট হয় না | Database + Config Parser + Guided Wizard + Optional OCR |
| Game Update-এ Keybinding বদলে যায় | Profile Version/Last Verified/Validation |
| Virtual Gamepad Driver জটিল | প্রথমে Keyboard/Mouse MVP; পরে Driver Research ও Signed Test |
| ViGEm Retired | এটিকে Production Dependency না করা |
| Admin/Anti-Cheat Conflict | User-mode input অগ্রাধিকার; Anti-Cheat bypass নয় |
| Wi-Fi Latency/Packet Loss | Diagnostics, sequence/timeout/reconnect, USB tethering option |
| Android নীরবে APK Install করতে পারে না | Auto Check + Download + User-confirmed Installer |
| Android Signing Key হারানো | নিরাপদ Offline Backup ও CI Secret |
| Tauri Updater Private Key হারানো | Encrypted Backup; কখনো Public Repo নয় |
| GitHub Release Build অসম্পূর্ণ | Publish-এর আগে সব Platform Job ও Manifest Validation বাধ্যতামূলক |

## 22. Official Technical References

- Tauri v2 Updater: https://v2.tauri.app/plugin/updater/
- Tauri Windows Installer: https://v2.tauri.app/distribute/windows-installer/
- GitHub Releases: https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases
- GitHub Release Management: https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository
- GitHub Actions Workflows: https://docs.github.com/en/actions
- Android PackageInstaller: https://developer.android.com/reference/android/content/pm/PackageInstaller
- Android App Signing: https://developer.android.com/studio/publish/app-signing
- Android Gradle Versioning: https://developer.android.com/build/gradle-tips
- Windows SendInput: https://learn.microsoft.com/en-us/windows/win32/api/winuser/nf-winuser-sendinput
- Windows Virtual HID Framework: https://learn.microsoft.com/en-us/windows-hardware/drivers/hid/virtual-hid-framework--vhf-
- Windows Process/Window APIs: https://learn.microsoft.com/en-us/windows/win32/api/winuser/nf-winuser-getforegroundwindow

---

## 23. চূড়ান্ত Product Requirement

**UNIVERSAL GAMEPAD এমন একটি Android + Windows Gaming Controller Platform হবে, যেখানে ফোনের Touch Button, Joystick ও Sensor Input Windows PC-তে Keyboard/Mouse বা Native Gamepad Input হিসেবে কাজ করবে। গেম শনাক্ত হলে অ্যাপটি Profile ও Layout নির্বাচন করবে; পরিচিত গেমে Config/Profile থেকে Keybinding সাজেস্ট বা শনাক্ত করবে, আর অজানা গেমে Guided Wizard ব্যবহার করে Keyboard Key-কে Jump/Sprint/Interact-এর মতো Mobile Button-এ রূপান্তর করবে। প্রতিটি Game-এর Layout আলাদা ও সম্পূর্ণ কাস্টমাইজযোগ্য হবে। GitHub Actions একটি Version Tag থেকে Windows Installer ও Android APK তৈরি, Sign এবং একই GitHub Release-এ প্রকাশ করবে। Windows App Signed Auto Updater দিয়ে Update করবে; Android App Update Check ও APK Download স্বয়ংক্রিয় করবে, কিন্তু সাধারণ Android নিরাপত্তা নিয়ম অনুযায়ী Install-এর শেষ অনুমতি ব্যবহারকারীকে দিতে হবে।**

**এই নথিই প্রজেক্টের Master Plan / Product Requirements Document (PRD)। বাস্তবায়নের সময় প্রতিটি Phase-এর Done Criteria পূরণ না হওয়া পর্যন্ত Phase সম্পূর্ণ ঘোষণা করা যাবে না।**
