# Reads and changes the save files of other apps, as root (saves/DeviceStore.kt). Every step is its own command:
#   save-store.sh list DIR               what is straight in DIR: "<mode, hex> <bytes> <seconds> ./<name>" on each line
#   save-store.sh read FILE TMP REF      copies FILE to TMP, owned and labelled like REF (Tandem's own folder)
#   save-store.sh write TMP FILE         copies TMP to FILE, making its folders: whole beside it (FILE.tandem-new, which
#                                        list leaves out), then in its place in one move
#   save-store.sh delete PATH            removes a file or a folder with everything in it
#   save-store.sh move FROM TO [work]    moves a file or folder to a name that is free: FROM stays as it is until TO is
#                                        there whole; cut short after that, the same move again finishes it. With work,
#                                        the app's working copy of TO (Peanuts Native's) is made the same just before
#   save-store.sh touch PATH [work]      gives the file, or every file in the folder, the time it is now; with work, the
#                                        files of its working copy the very same time
#   save-store.sh users ROOT TITLE       the user folders in ROOT that hold a save of TITLE, biggest first
# What is made gets its owner and SELinux label from the folder it goes into: a save with others can be called damaged.
# The last line is "ok", "none" (it isn't there), "full" or "failed". What can't be looked at is "failed", never "none";
# links are never followed, and nothing that holds one is copied or moved. One at a time (Launcher.kt).
base=/data
cmd="$1"; shift
# A full path to something inside one app's folder, or inside Tandem's kept saves: nothing else is ever touched.
inside() {
  case "$1" in *//*|*/./*|*/../*|*/.|*/..|*/) return 1 ;; esac
  p="${1#"$base"/}"
  [ "$p" != "$1" ] || return 1
  case "$p" in
    data/*) p="${p#data/}" ;;
    user/*|media/*)
      u="${p#*/}"; u="${u%%/*}"
      case "$u" in ""|*[!0-9]*) return 1 ;; esac
      case "$p" in
        "user/$u"/*) p="${p#"user/$u/"}" ;;
        "media/$u/Android/data"/*) p="${p#"media/$u/Android/data/"}" ;;
        "media/$u/ROMs/tandem/save-sync/backups"/?*|"media/$u/ROMs/tandem/saves"/?*) return 0 ;;
        *) return 1 ;;
      esac ;;
    *) return 1 ;;
  esac
  case "${p%%/*}" in ""|*[!A-Za-z0-9._]*) return 1 ;; esac
  case "$p" in */?*) return 0 ;; esac
  return 1
}
there() { [ -e "$1" ] || [ -L "$1" ]; }
absent() { there "$1" && return 1; case "$(LC_ALL=C ls -d "$1" 2>&1)" in *"No such file"*) return 0 ;; esac; return 1; }
# The one place that deletes.
drop() { inside "$1" || return 1; rm -rf "$1" && absent "$1"; }
owner() { stat -c %u:%g "$1"; }
# Some computers' stat answers with a sentence where there are no labels.
label() { c="$(stat -c %C "$1" 2>/dev/null)"; case "$c" in *" "*) ;; *) echo "$c" ;; esac; }
mark() { l="$(label "$2")"; case "$l" in ""|"?") [ ! -d /sys/fs/selinux ] ;; *) chcon -h $3 "$l" "$1" ;; esac; }
plain() { [ ! -L "$1" ] && odd="$(find "$1" ! -type f ! -type d)" && [ -z "$odd" ]; }
like() {
  plain "$1" || return 1
  chown -h -R "$(owner "$2")" "$1" || return 1
  find "$1" -type d -exec chmod 2770 {} + || return 1
  find "$1" -type f -exec chmod 660 {} + || return 1
  mark "$1" "$2" -R
}
sums() {
  if [ -f "$1" ]; then cksum < "$1"; return; fi
  ( cd "$1" && dirs="$(find . -type d)" && files="$(find . -type f -exec cksum {} +)" && printf '%s\n' "$dirs" "$files" | sort )
}
same() { a="$(sums "$1")" && b="$(sums "$2")" && [ -n "$a" ] && [ "$a" = "$b" ]; }
folders() {
  [ -L "$1" ] && return 1
  [ -d "$1" ] && return 0
  absent "$1" || return 1
  folders "$(dirname "$1")" || return 1
  mkdir "$1" && like "$1" "$(dirname "$1")"
}
# Copies of a write or move that was cut short, straight in [1].
sweep() {
  [ ! -L "$1" ] && [ -d "$1" ] || return 0
  find "$1" -mindepth 1 -maxdepth 1 -name '?*.tandem-new' | while read -r left; do drop "$left"; done
}
end() { sync; echo ok; exit 0; }
bad() { echo failed; exit 1; }
none() { absent "$1" && { echo none; exit 0; }; bad; }
# [1] whole as [2].tandem-new, like the folder it is in, on the storage and read back.
copy() {
  drop "$2.tandem-new" || bad
  said="$(LC_ALL=C cp -a "$1" "$2.tandem-new" 2>&1)" || { drop "$2.tandem-new"; case "$said" in *"o space left"*) echo full; exit 1 ;; esac; bad; }
  like "$2.tandem-new" "$(dirname "$2")" && sync && same "$1" "$2.tandem-new" || { drop "$2.tandem-new"; bad; }
}
inside "$1" || bad
case "$cmd" in read|write|move) inside "$2" || bad ;; esac
case "$cmd" in
list)
  [ ! -L "$1" ] && [ -d "$1" ] || none "$1"
  cd "$1" && all="$(find . -mindepth 1 -maxdepth 1 ! -name '*.tandem-new' -exec stat -c '%f %s %Y %n' {} +)" || bad
  [ -z "$all" ] || printf '%s\n' "$all"
  echo ok ;;
read)
  [ ! -L "$1" ] && [ -f "$1" ] || none "$1"
  [ ! -L "$2" ] && cp -P "$1" "$2" && chown -h "$(owner "$3")" "$2" && chmod 600 "$2" && mark "$2" "$3" || bad
  echo ok ;;
write)
  [ ! -L "$1" ] && [ -f "$1" ] || none "$1"
  if [ -L "$2" ] || [ ! -f "$2" ]; then absent "$2" || bad; fi
  folders "$(dirname "$2")" || bad
  sweep "$(dirname "$2")"
  copy "$1" "$2"
  mv -f "$2.tandem-new" "$2" || { drop "$2.tandem-new"; bad; }
  end ;;
delete)
  drop "$1" && drop "$1.tandem-new" || bad
  end ;;
move)
  there "$1" || none "$1"
  plain "$1" || bad
  if ! absent "$2"; then
    # The same move, cut short when all but FROM's going was done.
    plain "$2" && same "$1" "$2" && drop "$1" && end
    bad
  fi
  to="$(dirname "$2")"
  folders "$to" || bad
  sweep "$to"
  copy "$1" "$2"
  if [ "$3" = work ]; then
    copy "$1" "$2.work"
    drop "$2.work.old" || bad
    if there "$2.work"; then mv "$2.work" "$2.work.old" || bad; fi
    mv "$2.work.tandem-new" "$2.work" || { if there "$2.work.old"; then mv "$2.work.old" "$2.work"; fi; bad; }
  fi
  mv "$2.tandem-new" "$2" || {
    if [ "$3" = work ]; then drop "$2.work"; if there "$2.work.old"; then mv "$2.work.old" "$2.work"; fi; fi
    drop "$2.tandem-new"; bad; }
  if [ "$3" = work ]; then drop "$2.work.old"; fi
  sync
  drop "$1" || bad
  end ;;
touch)
  there "$1" || none "$1"
  plain "$1" || bad
  first="$(find "$1" -type f | head -n 1)"
  [ -n "$first" ] || { echo ok; exit 0; }
  touch -c "$first" && find "$1" -type f -exec touch -c -r "$first" {} + || bad
  if [ "$2" = work ] && there "$1.work"; then
    plain "$1.work" && find "$1.work" -type f -exec touch -c -r "$first" {} + || bad
  fi
  echo ok ;;
users)
  absent "$1" && { echo ok; exit 0; }
  [ -n "$2" ] && [ -d "$1" ] && ls -A "$1" >/dev/null || bad
  found=
  for u in "$1"/*; do
    if [ -L "$u" ] || [ ! -d "$u" ] || absent "$u/$2"; then continue; fi
    have="$(ls -A "$u/$2")" && size="$(du -sk "$u/$2" | cut -f1)" && [ -n "$size" ] || bad
    [ -z "$have" ] || found="$found$size $(basename "$u")
"
  done
  printf %s "$found" | sort -rn | cut -d' ' -f2
  echo ok ;;
*) echo "unknown command $cmd"; exit 1 ;;
esac
