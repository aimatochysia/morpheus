/*
 * wfm.exe for Morpheus: the app's "file manager" entry point. Opens Wine's own file manager
 * (winefile) with the same arguments. SPDX-License-Identifier: MIT
 */
#include <windows.h>
#include <shellapi.h>

int main(void)
{
    const char *cmd = GetCommandLineA();
    if (*cmd == '"') { cmd++; while (*cmd && *cmd != '"') cmd++; if (*cmd) cmd++; }
    else while (*cmd && *cmd != ' ' && *cmd != '\t') cmd++;
    while (*cmd == ' ' || *cmd == '\t') cmd++;
    ShellExecuteA(NULL, "open", "winefile.exe", *cmd ? cmd : NULL, NULL, SW_SHOWNORMAL);
    return 0;
}
