# Moves one game's save between two emulators' storage, as root (SaveSync.kt). Every step is its own command:
#   save-sync.sh users SAVE_ROOT TITLE      the user folders under Eden's save root that hold TITLE, biggest save
#                                           first (a user that only opened the game has a few bytes of it)
#   save-sync.sh age DIR                    the newest file time in DIR (seconds), 0 when it isn't there or has no files
#   save-sync.sh stage SRC STAGE REF        copies SRC to STAGE, owned and labelled like REF (Tandem's own folder);
#                                           says "staged" once all of it is there
#   save-sync.sh install SRC DST BACKUP work|none [keep]
# install first copies the save in DST, if any, whole into BACKUP/<time>, keeping the newest [keep] (20) there. The new
# save is made whole next to DST (DST.sync, read back, then DST.new), the old one is set aside (DST.old), the new one
# takes its place, is read back, and only then the old one goes. With "work", DST.work (Peanuts Native's working copy)
# gets the same just before, and goes back if DST can't be written. Cut short, DST.old stays: every step counts it as
# the save while DST isn't there, and install puts it back first, or keeps it with the backups when there is a DST again.
# File times are kept, so both copies then read as the same age and nothing is copied back. Owner and SELinux label come
# from DST's parent folder (a save with the wrong label can be called damaged); a backup gets those of the ROMs folder,
# so whoever plays can open it. It says "synced" at the end and only then.
# A save is files and folders: one that holds a link or anything else is left alone. What can't be looked at is never
# taken for not being there: the step ends, with "failed" and why, and nothing is changed. One at a time (Launcher.kt).
base=/data
cmd="$1"; shift
fail() { echo "failed: $1"; exit 2; }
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
        "media/$u/ROMs/tandem/save-sync/backups"/?*) return 0 ;;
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
# Whether it can be told, one way or the other.
known() { there "$1" || absent "$1"; }
# The one place that deletes.
drop() { inside "$1" || return 1; rm -rf "$1" && absent "$1"; }
owner() { stat -c %u:%g "$1"; }
# Some computers' stat answers with a sentence where there are no labels.
label() { c="$(stat -c %C "$1" 2>/dev/null)"; case "$c" in *" "*) ;; *) echo "$c" ;; esac; }
# [1], and what is in it, labelled like [2]. Without a label to give it is refused where Android has them.
mark() { l="$(label "$2")"; case "$l" in ""|"?") [ ! -d /sys/fs/selinux ] ;; *) chcon -h -R "$l" "$1" ;; esac; }
plain() { [ ! -L "$1" ] && odd="$(find "$1" ! -type f ! -type d)" && [ -z "$odd" ]; }
full() { [ ! -L "$1" ] && [ -d "$1" ] && have="$(ls -A "$1")" && [ -n "$have" ]; }
# Owner, modes and label of a folder like [2]'s, for all of [1].
dress() {
  chown -h -R "$(owner "$2")" "$1" && find "$1" -type d -exec chmod 2770 {} + && find "$1" -type f -exec chmod 660 {} + && mark "$1" "$2"
}
# What is in [1], read from the storage: two of the same hold the same.
sums() {
  if [ -f "$1" ]; then cksum < "$1"; return; fi
  ( cd "$1" && dirs="$(find . -type d)" && files="$(find . -type f -exec cksum {} +)" && printf '%s\n' "$dirs" "$files" | sort )
}
same() { a="$(sums "$1")" && b="$(sums "$2")" && [ -n "$a" ] && [ "$a" = "$b" ]; }
newest() {
  times="$(find "$1" -type f -exec stat -c %Y {} +)" || return 1
  n=0
  for t in $times; do [ "$t" -gt "$n" ] && n="$t"; done
  echo "$n"
}
# A save set aside by an install that was cut short goes back where nothing took its place. An app opened meanwhile may
# have made an empty folder: rmdir takes nothing else.
restore() {
  known "$1" && known "$1.old" || return 1
  there "$1.old" || return 0
  if [ -d "$1" ] && [ ! -L "$1" ]; then rmdir "$1" 2>/dev/null; fi
  if absent "$1"; then mv "$1.old" "$1" || return 1; fi
  return 0
}
case "$cmd" in
users)
  root="$1"; title="$2"
  inside "$root" && [ -n "$title" ] || fail "not a folder of saves"
  absent "$root" && exit 0
  [ -d "$root" ] && ls -A "$root" >/dev/null || fail "can't look in $root"
  found=
  for u in "$root"/*; do
    if [ -L "$u" ] || [ ! -d "$u" ]; then continue; fi
    d="$u/$title"
    if absent "$d"; then have=; else have="$(ls -A "$d")" || fail "can't look in a user's folder"; fi
    if [ -z "$have" ]; then d="$d.old"; if absent "$d"; then continue; fi; fi
    have="$(ls -A "$d")" && size="$(du -sk "$d" | cut -f1)" && [ -n "$size" ] || fail "can't look in a user's folder"
    [ -z "$have" ] || found="$found$size $(basename "$u")
"
  done
  printf %s "$found" | sort -rn | cut -d' ' -f2
  exit 0 ;;
age)
  inside "$1" || fail "not a save"
  at=0
  if ! absent "$1"; then [ -d "$1" ] && at="$(newest "$1")" || fail "can't look in $1"; fi
  if [ "$at" = 0 ] && ! absent "$1.old"; then [ -d "$1.old" ] && at="$(newest "$1.old")" || fail "can't look in $1.old"; fi
  echo "$at"
  exit 0 ;;
stage)
  src="$1"; stage="$2"; ref="$3"
  inside "$src" && inside "$stage" && inside "$ref" || fail "not a save, or nowhere to put it"
  restore "$src" || fail "can't look at $src"
  full "$src" || fail "no save in $src"
  plain "$src" || fail "not only files and folders in $src"
  drop "$stage" && mkdir -p "$(dirname "$stage")" || fail "no room to work in"
  cp -a "$src" "$stage" && plain "$stage" && same "$src" "$stage" && chown -h -R "$(owner "$ref")" "$stage" && chmod -R u+rwX "$stage" && mark "$stage" "$ref" || {
    drop "$stage"; fail "couldn't copy $src"; }
  echo staged
  exit 0 ;;
install)
  src="$1"; dst="$2"; backup="$3"; work="$4"; keep="${5:-20}"
  inside "$src" && inside "$dst" && inside "$backup" || fail "not a save, or nowhere to put it"
  case "$work" in work|none) ;; *) fail "work or none" ;; esac
  case "$keep" in ""|0*|????*|*[!0-9]*) fail "how many to keep" ;; esac
  full "$src" || fail "no save in $src"
  plain "$src" || fail "not only files and folders in $src"
  was="$(sums "$src")" && [ -n "$was" ] || fail "can't read $src"
  parent="$(dirname "$dst")"
  made=" "
  # The folder of the backups, and what is missing above it, like the ROMs folder they are in; root's own, from an
  # older Tandem, are put right too. Elsewhere like the nearest folder there is.
  shelf() {
    ref="${backup%%/ROMs/tandem/*}"
    if [ "$ref" != "$backup" ]; then ref="$ref/ROMs"; else ref="$(dirname "$backup")"; fi
    while absent "$ref"; do ref="$(dirname "$ref")"; done
    [ -d "$ref" ] && [ ! -L "$ref" ] || return 1
    q="$ref"; rest="${backup#"$ref"/}/"
    while [ -n "$rest" ]; do
      q="$q/${rest%%/*}"; rest="${rest#*/}"
      if absent "$q"; then mkdir "$q" || return 1; fi
      [ -d "$q" ] && [ ! -L "$q" ] || return 1
      if [ "$(owner "$q")" != "$(owner "$ref")" ] || [ "$(stat -c %a "$q")" != 2770 ]; then
        chown -h "$(owner "$ref")" "$q" && chmod 2770 "$q" || return 1
        l="$(label "$ref")"; case "$l" in ""|"?") [ ! -d /sys/fs/selinux ] || return 1 ;; *) chcon -h "$l" "$q" || return 1 ;; esac
      fi
    done
  }
  # Copies [1] into the backups, whole or not at all: under a name of its own until it has been read back.
  store() {
    plain "$1" && shelf || return 1
    stamp="$(date +%Y%m%d-%H%M%S)"; name="$stamp"; n=1
    while there "$backup/$name"; do n=$((n + 1)); [ "$n" -lt 100 ] || return 1; name="$stamp-$(printf %02d "$n")"; done
    drop "$backup/unfinished" && cp -a "$1" "$backup/unfinished" && same "$1" "$backup/unfinished" && dress "$backup/unfinished" "$ref" &&
      sync && mv "$backup/unfinished" "$backup/$name" || { drop "$backup/unfinished"; return 1; }
    made="$made$name "
  }
  # What an install that was cut short left. The save set aside goes back in its place, or, when there is one again (the
  # new one, or one the emulator made since: nobody can tell), to the backups. Where there was none before, the new one
  # that was already whole stays.
  settle() {
    known "$1.new" && restore "$1" || return 1
    if there "$1.old"; then
      if [ ! -d "$1.old" ] || full "$1.old"; then store "$1.old" || return 1; fi
      drop "$1.old" || return 1
    fi
    if absent "$1"; then
      if there "$1.new"; then mv "$1.new" "$1" || return 1; fi
    else drop "$1.new" || return 1; fi
    drop "$1.sync"
  }
  # The old one again, or nothing where there was nothing.
  back() {
    if there "$1.old"; then
      if there "$1"; then drop "$1" || return 1; fi
      mv "$1.old" "$1" && drop "$1.new"
    else drop "$1" && drop "$1.new"; fi
  }
  # The new save in [1]'s place, read back there; the old one stays aside.
  place() {
    cp -a "$src" "$1.sync" && plain "$1.sync" && [ "$(sums "$1.sync")" = "$was" ] && dress "$1.sync" "$parent" && sync && mv "$1.sync" "$1.new" || {
      drop "$1.sync"; return 1; }
    if there "$1"; then mv "$1" "$1.old" || { drop "$1.new"; return 1; }; fi
    # The app may have made one just now: that isn't ours to delete, and the old one is put away by the next install.
    absent "$1" || { drop "$1.new"; return 1; }
    mv "$1.new" "$1" && [ "$(sums "$1")" = "$was" ] && return 0
    back "$1"; return 1
  }
  # The app's saves folder may not exist yet (it has never saved): made like the app's own folder above it, never
  # as root, or the app can't open it.
  if absent "$parent"; then
    app="$(dirname "$parent")"
    [ ! -L "$app" ] && [ -d "$app" ] && mkdir "$parent" && dress "$parent" "$app" || fail "no folder for the save"
  fi
  [ ! -L "$parent" ] && [ -d "$parent" ] || fail "can't look in $parent"
  settle "$dst" || fail "can't look at $dst"
  if [ "$work" = work ]; then settle "$dst.work" || fail "can't look at $dst.work"; fi
  # Whatever is there now is kept first, unless it was looked into and is empty.
  if there "$dst"; then
    [ ! -L "$dst" ] || fail "a link where the save should be"
    if [ -d "$dst" ]; then have="$(ls -A "$dst")" || fail "can't look in $dst"; else have=file; fi
    if [ -n "$have" ]; then store "$dst" || fail "couldn't keep the save that is there"; fi
  fi
  if [ "$work" = work ]; then place "$dst.work" || fail "couldn't write $dst.work"; fi
  place "$dst" || { [ "$work" = none ] || back "$dst.work"; fail "couldn't write $dst"; }
  drop "$dst.old"
  [ "$work" = none ] || drop "$dst.work.old"
  # Only what has the shape of a backup's name, and never one just made.
  if [ "$made" != " " ]; then
    ls "$backup" | grep -E '^[0-9]{8}-[0-9]{6}(-[0-9]{2})?$' | sort -r | tail -n "+$((keep + 1))" | while read -r old; do
      case "$made" in *" $old "*) ;; *) [ -z "$old" ] || drop "$backup/$old" ;; esac
    done
  fi
  echo "synced $src -> $dst"
  exit 0 ;;
esac
echo "unknown command $cmd"; exit 1
