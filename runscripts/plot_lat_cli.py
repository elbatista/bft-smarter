import matplotlib
matplotlib.use("Agg")  # backend sem GUI

import os
import fnmatch
import matplotlib.pyplot as plt

def read_values_from_file(filepath):
    values = []
    with open(filepath, "r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            line = line.strip()
            if line:
                try:
                    values.append(float(line))
                except ValueError:
                    pass
    return values


def plot_client_files(root_dir):
    file_values = {}

    for dirpath, _, filenames in os.walk(root_dir):
        for fname in fnmatch.filter(filenames, "latCli*.txt"):
            filepath = os.path.join(dirpath, fname)
            values = read_values_from_file(filepath)
            if values:
                file_values[fname] = values

    if not file_values:
        print("Nenhum arquivo latCli*.txt encontrado.")
        return

    plt.figure(figsize=(12, 6))

    for filename, values in file_values.items():
        plt.plot(values, label=filename)

    plt.title("Valores por Linha – Arquivos latCli*.txt")
    plt.xlabel("Linha")
    plt.ylabel("Valor")
    plt.legend()
    plt.grid(True)
    plt.tight_layout()

    # salva o gráfico no arquivo
    plt.savefig("grafico_clientes_cav_4gb.png")
    print("Gráfico salvo como grafico_clientes.png")


if __name__ == "__main__":
    ROOT = "/home/elia/bft-smarter/experiments/read-most/4Replicas/ds4gb/cl9/vs1024/1200-cli/ckPer3000/exp#1/files"
    plot_client_files(ROOT)
