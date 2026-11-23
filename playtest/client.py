"""Open the official launcher for a local Minecraft Java 1.21.4 playtest."""
import os
import subprocess
import sys
import webbrowser
from pathlib import Path


DOWNLOAD_PAGE = "https://www.minecraft.net/download"


def open_windows_launcher() -> bool:
    # The standalone installer and Microsoft Store use different launch mechanisms.
    for variable in ("ProgramFiles(x86)", "ProgramFiles"):
        directory = os.environ.get(variable)
        if directory:
            launcher = Path(directory) / "Minecraft Launcher" / "MinecraftLauncher.exe"
            if launcher.is_file():
                subprocess.Popen([str(launcher)])
                return True

    query = ("Get-StartApps | Where-Object { "
             "$_.AppID -like 'Microsoft.4297127D64EC6_8wekyb3d8bbwe!*' } "
             "| Select-Object -First 1 -ExpandProperty AppID")
    result = subprocess.run(
        ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", query],
        capture_output=True, timeout=10,
    )
    app_id = result.stdout.decode("ascii", errors="ignore").strip()
    if result.returncode == 0 and app_id.startswith("Microsoft.4297127D64EC6_8wekyb3d8bbwe!"):
        subprocess.Popen(["explorer.exe", "shell:AppsFolder\\" + app_id])
        return True
    return False


def launch_client() -> None:
    print("在 Minecraft Launcher 中选择 Java 版 → 安装配置 → 新建，"
          "版本选择 release 1.21.4。已有此配置可直接点击「开始游戏」。")
    print("进游戏后打开「多人游戏 → 直接连接」，输入 127.0.0.1:25565，进服时接受资源包。")
    try:
        if sys.platform == "darwin":
            # Launch Services finds applications in both /Applications and ~/Applications.
            for name in ("Minecraft", "Minecraft Launcher"):
                result = subprocess.run(["/usr/bin/open", "-a", name], capture_output=True)
                if result.returncode == 0:
                    return
        elif sys.platform == "win32" and open_windows_launcher():
            return
    except (OSError, subprocess.TimeoutExpired) as error:
        print(f"打开本机启动器时遇到问题：{error}")

    print(f"可从官方页面安装启动器，登录拥有 Java 版的微软账号，然后选择上述版本。\n{DOWNLOAD_PAGE}")
    webbrowser.open(DOWNLOAD_PAGE)


if __name__ == "__main__":
    launch_client()
