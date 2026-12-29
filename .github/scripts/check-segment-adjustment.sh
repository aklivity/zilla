#!/bin/bash
# Fails when Java source outside the buffer implementations reads a buffer's segment() with the plain
# wrapAdjustment() instead of wrapAdjustmentEx().
#
# wrapAdjustment() is the offset into the wrapped array or ByteBuffer, an int. A segment() is addressed at
# wrapAdjustmentEx(), a long, whose value depends on how the buffer was wrapped, so a segment() paired with
# wrapAdjustment() reads the wrong bytes for some buffers. The buffer implementations in runtime/common-agrona
# define both and are exempt.
#
# Usage: check-segment-adjustment.sh [root]   (root defaults to the current directory)

root="${1:-.}"
status=0

while IFS= read -r file
do
    if grep -qE '(^|[^A-Za-z0-9_])segment\(\)' "$file"
    then
        echo "::error file=${file#./}::segment() is paired with wrapAdjustment(); address the segment at wrapAdjustmentEx()"
        status=1
    fi
done < <(grep -rlE '(^|[^A-Za-z0-9_])wrapAdjustment\(\)' --include='*.java' \
    --exclude-dir=target --exclude-dir=.git "$root" | grep -v '/runtime/common-agrona/')

exit $status
