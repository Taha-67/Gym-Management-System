# Install GymStack

1. Download `GymStack-Local-Setup.zip` from the [GymStack 1.1.0 release](https://github.com/Taha-67/Gym-Management-System/releases/tag/v1.1.0) or transfer it by USB. Compare `Get-FileHash -Algorithm SHA256 GymStack-Local-Setup.zip` with the published `.sha256` file.
2. Right-click the ZIP in File Explorer and choose **Extract All**. Open the extracted `GymStack` folder.
3. Double-click **`GymStack.exe`**. Keep it beside the bundled `app` and `runtime` folders.
4. GymStack starts in **Demo** on first launch with fictional members, trainers, subscriptions and fees. Use **Workspace** to switch between Demo and Live or reset the fictional records.
5. Use **Export** to save a text report. In **Payments**, select a payment and choose **Save receipt**.
6. Close the window normally and double-click `GymStack.exe` again to resume your records.

## Data and requirements

- The portable image targets Windows 11 x64. Windows 10, ARM and 32-bit Windows are outside the verified configuration.
- Java 21 and JavaFX are included. Launching the extracted app requires no Java, Maven, Git, administrator access or internet connection.
- Records live in `%LOCALAPPDATA%\GymStack\data`. `demo.ser` contains Demo records, `gym.ser` contains Live records, and `workspace.txt` tracks the active workspace. Back up or transfer that folder with GymStack closed. The ZIP starts with no saved records.
- `Project Source` contains the complete project. `licenses` and `runtime/legal` contain the notices.

## Troubleshooting

- Extract the whole ZIP before launching. Keep the files in the extracted folder together.
- If GymStack reports that the workspace is already open, close the other GymStack window before retrying.
- If the app reports an unreadable workspace, preserve the data folder before changing files. Use **Try again** after fixing folder access.
- If Windows security or an organizational policy blocks the executable, verify your copy against the published SHA-256 file and contact your system administrator about approved execution.
