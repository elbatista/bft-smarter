import os
import re
import statistics

def extract_value(line):
    """
    Extracts the numeric value after the last ':' in lines like:
        Tp at XYZ : 123
    """
    match = re.search(r"Tp at.*:\s*(\d+)", line)
    return int(match.group(1)) if match else None


def find_values(root_dir):
    values = []

    for dirpath, _, filenames in os.walk(root_dir):
        for fname in filenames:
            # match files that end exactly with " copy.txt"
            if fname.endswith(" copy.txt"):
                file_path = os.path.join(dirpath, fname)

                with open(file_path, "r", encoding="utf-8", errors="ignore") as f:
                    for line in f:
                        if line.strip().startswith("Tp at"):
                            value = extract_value(line)
                            if value is not None:
                                values.append(value)

    return values


def main():
    DIRECTORY = "/home/elia/bft-smarter/experiments/read-most/4Replicas/ds4gb/cl9/vs1024/1200-cli/ckPer3000/exp#1/logs"   # <-- change this

    values = find_values(DIRECTORY)

    if not values:
        print("No Tp values found.")
        return

    print("Total values:", len(values))
    print("Min:", min(values))
    print("Max:", max(values))
    print("Avg:", round(statistics.mean(values), 2))


if __name__ == "__main__":
    main()
