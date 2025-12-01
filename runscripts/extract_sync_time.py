import os
import re
import statistics

def extract_ms_from_line(line):
    """
    Extract a millisecond value from a line.
    Example matches:
        "latency: 123 ms"
        "took = 45ms"
    """
    match = re.search(r"(\d+)\s*ms", line, re.IGNORECASE)
    return int(match.group(1)) if match else None

def find_ms_values(root_dir, target_filename, keyword):
    ms_values = []

    for dirpath, _, filenames in os.walk(root_dir):
        if target_filename in filenames:
            file_path = os.path.join(dirpath, target_filename)

            with open(file_path, "r", encoding="utf-8", errors="ignore") as f:
                for line in f:
                    if keyword in line:
                        ms = extract_ms_from_line(line)
                        if ms is not None:
                            ms_values.append(ms)
                        break  # stop after first matching line

    return ms_values


def main():
    DIRECTORY = "/home/elia/bft-smarter/experiments/read-most/7Replicas"       # change me
    TARGET_FILE = "replica1.txt"           # filename to look for
    KEYWORD = "-- State transfer took"     # line must contain this substring

    ms_values = find_ms_values(DIRECTORY, TARGET_FILE, KEYWORD)

    if not ms_values:
        print("No ms values found.")
        return

    print("Files processed:", len(ms_values))
    print("Min:", min(ms_values), "ms")
    print("Max:", max(ms_values), "ms")
    print("Avg:", round(statistics.mean(ms_values), 2), "ms")


if __name__ == "__main__":
    main()
