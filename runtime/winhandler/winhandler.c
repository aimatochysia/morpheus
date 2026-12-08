/*
 * winhandler.exe for Morpheus: the Windows-side half of com.winlator.winhandler.WinHandler.
 * Written from the app's side of the protocol (UDP on 127.0.0.1, little endian):
 * this program listens on port 7946 and talks to the app on port 7947.
 *
 * Usage (inside Wine):  winhandler.exe <program> [arguments...]
 * Starts <program>, tells the app it is ready (INIT) and then serves the app's requests:
 * start programs, list/kill processes, set CPU affinity, inject mouse and keyboard input,
 * bring a window to the front and set the clipboard.
 *
 * SPDX-License-Identifier: MIT
 */
#define WIN32_LEAN_AND_MEAN
#include <winsock2.h>
#include <windows.h>
#include <tlhelp32.h>
#include <psapi.h>
#include <shellapi.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

enum {
    REQ_EXIT = 0, REQ_INIT = 1, REQ_EXEC = 2, REQ_KILL_PROCESS = 3, REQ_LIST_PROCESSES = 4,
    REQ_GET_PROCESS = 5, REQ_SET_PROCESS_AFFINITY = 6, REQ_MOUSE_EVENT = 7,
    REQ_KEYBOARD_EVENT = 11, REQ_BRING_TO_FRONT = 12, REQ_CURSOR_POS_FEEDBACK = 13,
    REQ_SET_CLIPBOARD = 14,
};

#define CLIENT_PORT 7946
#define SERVER_PORT 7947
#define PACKET_SIZE 64

static SOCKET sock = INVALID_SOCKET;
static struct sockaddr_in server_addr;

static int32_t rd_i32(const uint8_t *p) { int32_t v; memcpy(&v, p, 4); return v; }
static int16_t rd_i16(const uint8_t *p) { int16_t v; memcpy(&v, p, 2); return v; }
static int64_t rd_i64(const uint8_t *p) { int64_t v; memcpy(&v, p, 8); return v; }

static void send_to_app(const uint8_t *data, int len)
{
    sendto(sock, (const char *)data, len, 0, (struct sockaddr *)&server_addr, sizeof(server_addr));
}

/* Copies a length-prefixed, not NUL-terminated string out of a packet. */
static void copy_str(char *dst, size_t dst_size, const uint8_t *src, int len, const uint8_t *end)
{
    if (len < 0) len = 0;
    if (src + len > end) len = (int)(end - src);
    if ((size_t)len >= dst_size) len = (int)dst_size - 1;
    memcpy(dst, src, len);
    dst[len] = 0;
}

static BOOL name_matches(const char *exe, const char *wanted)
{
    return wanted[0] && lstrcmpiA(exe, wanted) == 0;
}

static void run_program(const char *file, const char *params)
{
    char dir[MAX_PATH] = "";
    char *slash;
    SHELLEXECUTEINFOA info;

    lstrcpynA(dir, file, MAX_PATH);
    slash = strrchr(dir, '\\');
    if (!slash) slash = strrchr(dir, '/');
    if (slash) *slash = 0; else dir[0] = 0;

    memset(&info, 0, sizeof(info));
    info.cbSize = sizeof(info);
    info.fMask = SEE_MASK_NOASYNC | SEE_MASK_FLAG_NO_UI;
    info.lpVerb = "open";
    info.lpFile = file;
    info.lpParameters = params && params[0] ? params : NULL;
    info.lpDirectory = dir[0] ? dir : NULL;
    info.nShow = SW_SHOWNORMAL;
    if (!ShellExecuteExA(&info))
        fprintf(stderr, "winhandler: cannot start %s (error %lu)\n", file, GetLastError());
}

static void kill_processes(const char *name, DWORD pid)
{
    PROCESSENTRY32 entry;
    HANDLE snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);
    if (snap == INVALID_HANDLE_VALUE) return;
    entry.dwSize = sizeof(entry);
    for (BOOL ok = Process32First(snap, &entry); ok; ok = Process32Next(snap, &entry)) {
        if ((pid && entry.th32ProcessID == pid) || name_matches(entry.szExeFile, name)) {
            HANDLE h = OpenProcess(PROCESS_TERMINATE, FALSE, entry.th32ProcessID);
            if (h) { TerminateProcess(h, 0); CloseHandle(h); }
        }
    }
    CloseHandle(snap);
}

static void list_processes(void)
{
    PROCESSENTRY32 entry;
    int count = 0, index = 0;
    HANDLE snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);

    if (snap == INVALID_HANDLE_VALUE) {
        uint8_t empty[PACKET_SIZE] = { REQ_GET_PROCESS };
        send_to_app(empty, PACKET_SIZE); /* numProcesses = 0 */
        return;
    }
    entry.dwSize = sizeof(entry);
    for (BOOL ok = Process32First(snap, &entry); ok; ok = Process32Next(snap, &entry)) count++;
    if (count == 0) {
        uint8_t empty[PACKET_SIZE] = { REQ_GET_PROCESS };
        send_to_app(empty, PACKET_SIZE);
    }
    for (BOOL ok = Process32First(snap, &entry); ok && index < count; ok = Process32Next(snap, &entry), index++) {
        uint8_t p[PACKET_SIZE] = { 0 };
        int16_t n = (int16_t)count, i = (int16_t)index;
        int32_t pid = (int32_t)entry.th32ProcessID, affinity = 0;
        int64_t memory = 0;
        uint8_t wow64 = 0;
        HANDLE h = OpenProcess(PROCESS_QUERY_INFORMATION | PROCESS_VM_READ, FALSE, entry.th32ProcessID);
        if (h) {
            PROCESS_MEMORY_COUNTERS pmc;
            DWORD_PTR pmask, smask;
            BOOL is_wow64 = FALSE;
            if (GetProcessMemoryInfo(h, &pmc, sizeof(pmc))) memory = (int64_t)pmc.WorkingSetSize;
            if (GetProcessAffinityMask(h, &pmask, &smask)) affinity = (int32_t)pmask;
            if (IsWow64Process(h, &is_wow64)) wow64 = is_wow64 ? 1 : 0;
            CloseHandle(h);
        }
        p[0] = REQ_GET_PROCESS;
        /* p[1..4]: length, skipped by the app */
        memcpy(p + 5, &n, 2);
        memcpy(p + 7, &i, 2);
        memcpy(p + 9, &pid, 4);
        memcpy(p + 13, &memory, 8);
        memcpy(p + 21, &affinity, 4);
        p[25] = wow64;
        lstrcpynA((char *)p + 26, entry.szExeFile, 32);
        send_to_app(p, PACKET_SIZE);
    }
    CloseHandle(snap);
}

static void set_affinity(DWORD pid, DWORD mask, const char *name)
{
    PROCESSENTRY32 entry;
    HANDLE snap;
    if (pid) {
        HANDLE h = OpenProcess(PROCESS_SET_INFORMATION, FALSE, pid);
        if (h) { SetProcessAffinityMask(h, mask); CloseHandle(h); }
        return;
    }
    snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);
    if (snap == INVALID_HANDLE_VALUE) return;
    entry.dwSize = sizeof(entry);
    for (BOOL ok = Process32First(snap, &entry); ok; ok = Process32Next(snap, &entry)) {
        if (name_matches(entry.szExeFile, name)) {
            HANDLE h = OpenProcess(PROCESS_SET_INFORMATION, FALSE, entry.th32ProcessID);
            if (h) { SetProcessAffinityMask(h, mask); CloseHandle(h); }
        }
    }
    CloseHandle(snap);
}

static void mouse_event_in(DWORD flags, int dx, int dy, int wheel, BOOL feedback)
{
    INPUT in;
    memset(&in, 0, sizeof(in));
    in.type = INPUT_MOUSE;
    in.mi.dx = dx;
    in.mi.dy = dy;
    in.mi.dwFlags = flags; /* the app sends MOUSEEVENTF_* values */
    if (flags & (MOUSEEVENTF_WHEEL | MOUSEEVENTF_HWHEEL)) in.mi.mouseData = (DWORD)wheel;
    else if (flags & (MOUSEEVENTF_XDOWN | MOUSEEVENTF_XUP)) in.mi.mouseData = wheel ? (DWORD)wheel : XBUTTON1;
    SendInput(1, &in, sizeof(in));
    if (feedback) {
        POINT pt;
        if (GetCursorPos(&pt)) {
            uint8_t p[5];
            int16_t x = (int16_t)pt.x, y = (int16_t)pt.y;
            p[0] = REQ_CURSOR_POS_FEEDBACK;
            memcpy(p + 1, &x, 2);
            memcpy(p + 3, &y, 2);
            send_to_app(p, sizeof(p));
        }
    }
}

static void keyboard_event_in(BYTE vkey, DWORD flags)
{
    INPUT in;
    memset(&in, 0, sizeof(in));
    in.type = INPUT_KEYBOARD;
    in.ki.wVk = vkey;
    in.ki.wScan = (WORD)MapVirtualKeyA(vkey, MAPVK_VK_TO_VSC);
    in.ki.dwFlags = flags; /* KEYEVENTF_* values */
    SendInput(1, &in, sizeof(in));
}

struct find_window { DWORD pid; HWND found; };

static BOOL CALLBACK find_window_cb(HWND hwnd, LPARAM lp)
{
    struct find_window *fw = (struct find_window *)lp;
    DWORD pid = 0;
    GetWindowThreadProcessId(hwnd, &pid);
    if (pid == fw->pid && IsWindowVisible(hwnd) && !GetWindow(hwnd, GW_OWNER)) {
        fw->found = hwnd;
        return FALSE;
    }
    return TRUE;
}

static void bring_to_front(const char *name, HWND handle)
{
    HWND target = handle;
    if (!target && name[0]) {
        PROCESSENTRY32 entry;
        HANDLE snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);
        if (snap == INVALID_HANDLE_VALUE) return;
        entry.dwSize = sizeof(entry);
        for (BOOL ok = Process32First(snap, &entry); ok && !target; ok = Process32Next(snap, &entry)) {
            if (name_matches(entry.szExeFile, name)) {
                struct find_window fw = { entry.th32ProcessID, NULL };
                EnumWindows(find_window_cb, (LPARAM)&fw);
                target = fw.found;
            }
        }
        CloseHandle(snap);
    }
    if (!target) return;
    if (IsIconic(target)) ShowWindow(target, SW_RESTORE);
    SetForegroundWindow(target);
    BringWindowToTop(target);
}

static void set_clipboard(const char *text, int len)
{
    int wlen = MultiByteToWideChar(CP_UTF8, 0, text, len, NULL, 0);
    HGLOBAL mem = GlobalAlloc(GMEM_MOVEABLE, (wlen + 1) * sizeof(WCHAR));
    WCHAR *w;
    if (!mem) return;
    w = GlobalLock(mem);
    MultiByteToWideChar(CP_UTF8, 0, text, len, w, wlen);
    w[wlen] = 0;
    GlobalUnlock(mem);
    if (OpenClipboard(NULL)) {
        EmptyClipboard();
        if (!SetClipboardData(CF_UNICODETEXT, mem)) GlobalFree(mem);
        CloseClipboard();
    } else {
        GlobalFree(mem);
    }
}

static void start_from_command_line(void)
{
    /* Everything after our own name: "<program>" [arguments], quotes kept for the program. */
    const char *cmd = GetCommandLineA();
    char file[MAX_PATH * 2];
    const char *rest;
    size_t n = 0;

    if (*cmd == '"') { cmd++; while (*cmd && *cmd != '"') cmd++; if (*cmd) cmd++; }
    else while (*cmd && *cmd != ' ' && *cmd != '\t') cmd++;
    while (*cmd == ' ' || *cmd == '\t') cmd++;
    if (!*cmd) return;

    if (*cmd == '"') {
        cmd++;
        while (*cmd && *cmd != '"' && n < sizeof(file) - 1) file[n++] = *cmd++;
        if (*cmd == '"') cmd++;
    } else {
        while (*cmd && *cmd != ' ' && *cmd != '\t' && n < sizeof(file) - 1) file[n++] = *cmd++;
    }
    file[n] = 0;
    rest = cmd;
    while (*rest == ' ' || *rest == '\t') rest++;
    run_program(file, rest);
}

int main(void)
{
    WSADATA wsa;
    struct sockaddr_in local;
    uint8_t buf[2048];
    uint8_t init = REQ_INIT;

    if (WSAStartup(MAKEWORD(2, 2), &wsa) != 0) return 1;
    sock = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP);
    if (sock == INVALID_SOCKET) return 1;

    memset(&local, 0, sizeof(local));
    local.sin_family = AF_INET;
    local.sin_port = htons(CLIENT_PORT);
    local.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    if (bind(sock, (struct sockaddr *)&local, sizeof(local)) != 0) {
        /* Another winhandler already serves the app: just start the program. */
        start_from_command_line();
        return 0;
    }
    memset(&server_addr, 0, sizeof(server_addr));
    server_addr.sin_family = AF_INET;
    server_addr.sin_port = htons(SERVER_PORT);
    server_addr.sin_addr.s_addr = htonl(INADDR_LOOPBACK);

    start_from_command_line();
    send_to_app(&init, 1);

    for (;;) {
        int len = recv(sock, (char *)buf, sizeof(buf), 0);
        const uint8_t *end = buf + (len > 0 ? len : 0);
        if (len <= 0) continue;

        switch (buf[0]) {
        case REQ_EXIT:
            closesocket(sock);
            WSACleanup();
            return 0;
        case REQ_EXEC: {
            char file[MAX_PATH * 2], params[2048];
            int flen, plen;
            if (len < 13) break;
            flen = rd_i32(buf + 5);
            plen = rd_i32(buf + 9);
            copy_str(file, sizeof(file), buf + 13, flen, end);
            copy_str(params, sizeof(params), buf + 13 + (flen > 0 ? flen : 0), plen, end);
            run_program(file, params);
            break;
        }
        case REQ_KILL_PROCESS: {
            char name[64];
            int nlen;
            if (len < 5) break;
            nlen = rd_i32(buf + 1);
            copy_str(name, sizeof(name), buf + 5, nlen, end);
            kill_processes(name, len >= 9 + nlen ? (DWORD)rd_i32(buf + 5 + nlen) : 0);
            break;
        }
        case REQ_LIST_PROCESSES:
            list_processes();
            break;
        case REQ_SET_PROCESS_AFFINITY: {
            char name[64];
            if (len < 14) break;
            copy_str(name, sizeof(name), buf + 14, buf[13], end);
            set_affinity((DWORD)rd_i32(buf + 5), (DWORD)rd_i32(buf + 9), name);
            break;
        }
        case REQ_MOUSE_EVENT:
            if (len < 16) break;
            mouse_event_in((DWORD)rd_i32(buf + 5), rd_i16(buf + 9), rd_i16(buf + 11), rd_i16(buf + 13), buf[15]);
            break;
        case REQ_KEYBOARD_EVENT:
            if (len < 6) break;
            keyboard_event_in(buf[1], (DWORD)rd_i32(buf + 2));
            break;
        case REQ_BRING_TO_FRONT: {
            char name[64];
            int nlen;
            if (len < 5) break;
            nlen = rd_i32(buf + 1);
            copy_str(name, sizeof(name), buf + 5, nlen, end);
            bring_to_front(name, len >= 13 + nlen ? (HWND)(intptr_t)rd_i64(buf + 5 + nlen) : NULL);
            break;
        }
        case REQ_SET_CLIPBOARD: {
            /* The text follows in a second packet. */
            int tlen = len >= 5 ? rd_i32(buf + 1) : 0;
            if (tlen > 0 && tlen < (int)sizeof(buf)) {
                int got = recv(sock, (char *)buf, sizeof(buf), 0);
                if (got > 0) set_clipboard((const char *)buf, got < tlen ? got : tlen);
            }
            break;
        }
        default:
            break;
        }
    }
}
