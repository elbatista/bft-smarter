#!/usr/bin/env bash

# Usage:
# ./extract_generic_compute.sh dir percentile1 [percentile2 ...]
# ./extract_generic_compute.sh param1 param2 dir percentile1 [percentile2 ...]
#
# Examples:
# ./extract_generic_compute.sh /path/to/dir 50 90 99
# ./extract_generic_compute.sh 100 200 /path/to/dir 50 90 99

if [ $# -lt 2 ]; then
  echo "Usage:"
  echo "  $0 dir percentile1 [percentile2 ...]"
  echo "  $0 param1 param2 dir percentile1 [percentile2 ...]"
  exit 1
fi

# Determine if first two params are numbers (range) or not
if [[ $1 =~ ^[0-9]+$ && $2 =~ ^[0-9]+$ ]]; then
  param1=$1
  param2=$2
  dir=$3
  shift 3
else
  param1=""
  param2=""
  dir=$1
  shift 1
fi

percentiles=("$@")

# Function to compute percentile from sorted list passed via stdin
compute_percentile() {
  perc=$1
  awk -v p="$perc" '
    BEGIN { n = 0 }
    { a[n++] = $1 }
    END {
      if (n == 0) {
        print "NaN"
      } else {
        idx = (p/100)*(n-1)
        i = int(idx)
        if (i == idx) {
          print a[i]
        } else {
          frac = idx - i
          print a[i]*(1-frac) + a[i+1]*frac
        }
      }
    }
  '
}

# Extract dataset
if [ -n "$param1" ] && [ -n "$param2" ]; then
  dataset=$(awk -v p1="$param1" -v p2="$param2" 'NR >= p1 && NR <= p2 {print $1}' "$dir"/latCli* 2>/dev/null)
  label="Lines $param1 to $param2"
else
  dataset=$(awk '{print $1}' "$dir"/latCli* 2>/dev/null)
  label="All lines"
fi

if [ -z "$dataset" ]; then
  echo "No data found in $dir/latCli*"
  exit 1
fi

# Compute average
avg=$(echo "$dataset" | awk '{sum+=$1; count++} END {if(count>0) print sum/count; else print "NaN"}')

# Sort dataset for percentiles
sorted_dataset=$(echo "$dataset" | sort -n)

# Print consolidated results
echo "====== Consolidated Results ======"
echo "$label across all files in $dir"
echo "  Average: $avg"
for perc in "${percentiles[@]}"; do
  pval=$(echo "$sorted_dataset" | compute_percentile "$perc")
  echo "  ${perc}th percentile: $pval"
done

echo -n "$avg & "
for perc in "${percentiles[@]}"; do
  pval=$(echo "$sorted_dataset" | compute_percentile "$perc")
  echo -n " $pval &"
done
echo ''
echo "==================================="
