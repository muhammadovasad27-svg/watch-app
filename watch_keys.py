#!/usr/bin/env python3
import socket
import sys
import time

PORT = 8888
END_MARKER = "<<END>>"


def recv_until_marker(sock: socket.socket) -> str:
    buffer = []
    while True:
        chunk = sock.recv(4096)
        if not chunk:
            raise ConnectionError("Соединение разорвано часами.")
        buffer.append(chunk.decode("utf-8", errors="replace"))
        joined = "".join(buffer)
        if END_MARKER in joined:
            response, _ = joined.split(END_MARKER, 1)
            return response.strip()


def send_command(sock: socket.socket, command: str) -> str:
    sock.sendall((command.strip() + "\n").encode("utf-8"))
    return recv_until_marker(sock)


def main() -> None:
    ip = sys.argv[1].strip() if len(sys.argv) > 1 else input("Введите IP часов: ").strip()
    if not ip:
        print("IP-адрес не указан.")
        return

    try:
        sock = socket.create_connection((ip, PORT), timeout=10.0)
        sock.settimeout(15.0)
    except OSError as exc:
        print(f"Ошибка подключения: {exc}")
        return

    with sock:
        print("=== Информация о физических кнопках часов ===")
        print(send_command(sock, "KEY_INFO"))
        print("\n=== Режим живого мониторинга кнопок ===")
        print("Нажимайте кнопки или крутите колесико на часах (Ctrl+C для выхода)...\n")

        seen_lines = set()
        recorded_codes = []

        while True:
            try:
                raw = send_command(sock, "KEY_LIVE")
                if raw != "NO_KEYS_YET":
                    for line in raw.splitlines():
                        if line not in seen_lines:
                            seen_lines.add(line)
                            print(line)
                            parts = line.split("|")
                            if len(parts) >= 2 and "code=" in parts[1]:
                                code = parts[1].strip().replace("code=", "")
                                recorded_codes.append(code)
                                if len(recorded_codes) >= 3:
                                    sample = ",".join(recorded_codes[-4:])
                                    print(f"  -> Пример комбинации: {sample}")
                time.sleep(0.5)
            except KeyboardInterrupt:
                print("\nМониторинг остановлен.")
                break
            except Exception as exc:
                print(f"Ошибка связи: {exc}")
                break


if __name__ == "__main__":
    main()
