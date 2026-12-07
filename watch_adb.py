#!/usr/bin/env python3
import socket
import sys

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


def print_help() -> None:
    print(
        "\nДоступные команды:\n"
        "  PING                        - проверка связи\n"
        "  INFO                        - модель, Android, батарея, память\n"
        "  KEY_INFO                    - раскладка физических кнопок часов\n"
        "  KEY_LIVE                    - последние нажатые кнопки и их действие\n"
        "  SET_SPACE_PATTERN 24,25,24  - задать комбинацию 2-го пространства\n"
        "  SET_PANIC_PATTERN 25,25,25  - задать комбинацию PANIC\n"
        "  OPEN_SPACE                  - открыть 2-е пространство\n"
        "  SHELL <команда>             - выполнить разрешенную shell-команду\n"
        "  APPS                        - список установленных пакетов\n"
        "  LAUNCH <package>            - запустить приложение\n"
        "  CLEAN_RECENT                - удалить фото/скриншоты за последний час\n"
        "  PANIC                       - очистка и возврат в Калькулятор\n"
        "  help / exit                 - справка / выход\n"
    )


def main() -> None:
    ip = sys.argv[1].strip() if len(sys.argv) > 1 else input("Введите IP часов: ").strip()
    if not ip:
        print("IP-адрес не указан.")
        return

    print(f"Подключение к {ip}:{PORT}...")
    try:
        sock = socket.create_connection((ip, PORT), timeout=10.0)
        sock.settimeout(30.0)
    except OSError as exc:
        print(f"Ошибка подключения: {exc}")
        return

    with sock:
        try:
            pong = send_command(sock, "PING")
            print(f"Ответ часов: {pong}")
        except Exception as exc:
            print(f"Не удалось проверить связь: {exc}")
            return

        print("Соединение установлено. Введите 'help' для списка команд.")
        while True:
            try:
                cmd = input("watch-adb> ").strip()
            except (EOFError, KeyboardInterrupt):
                print("\nВыход.")
                break

            if not cmd:
                continue
            if cmd.lower() in ("exit", "quit"):
                break
            if cmd.lower() == "help":
                print_help()
                continue

            try:
                response = send_command(sock, cmd)
                print(response)
            except Exception as exc:
                print(f"Ошибка обмена: {exc}")
                break


if __name__ == "__main__":
    main()
