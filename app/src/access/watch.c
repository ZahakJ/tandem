/*
 * watch: says when something may have happened to a game, so that nobody has to look all the time (GameExit.kt,
 * docs/DEVICE-ACCESS.md). The helper (access/Helper.kt) starts it with the shell's rights and may then rest; it lives
 * on by itself, a process of a few hundred kilobytes and Android's own logcat.
 *
 *   libwatch.so <package>        one byte on its output for each event that may matter, and one for the first line it
 *                                reads at all: until then Tandem can't know that it may read the log
 *
 * It reads four tags of Android's events log, the last few and then as they come: an activity finished, a task gone, a process gone, another
 * activity in front. Of a line only the tag and the package are looked at. Nothing of it is passed on, logged or kept.
 *
 * Its output is a pipe Tandem reads. It waits on that pipe as well as on the log, so it ends the moment Tandem closes
 * it, is updated, turned off or killed; and logcat ends with it.
 */
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/prctl.h>
#include <sys/wait.h>
#include <unistd.h>

#ifndef LOGCAT
#define LOGCAT "/system/bin/logcat"
#endif

static const char *const tags[] = {"wm_finish_activity", "wm_task_removed", "am_proc_died", "wm_set_resumed_activity"};

/* Whether [line] is about [game]: its name there whole. Any other activity in front matters too. */
static int matters(const char *line, const char *game) {
	const char *at;
	size_t n = strlen(game);

	if (!strncmp(line, "I/wm_set_resumed_activity", 25)) return 1;
	for (at = strstr(line, game); at; at = strstr(at + 1, game)) {
		char before = at == line ? ' ' : at[-1], after = at[n];
		if ((before == ',' || before == ' ') && (after == ',' || after == '/' || after == ':' || after == ']')) return 1;
	}
	return 0;
}

static pid_t follow_log(int to) {
	const char *args[16] = {"logcat", "-b", "events", "-v", "brief", "-T", "500", "-s"};
	char want[4][40];
	int n = 8;
	pid_t me = getpid(), pid = fork();

	if (pid) return pid;
	/* Never without the one that reads it. */
	if (prctl(PR_SET_PDEATHSIG, SIGKILL) || getppid() != me) _exit(1);
	if (dup2(to, 1) < 0) _exit(1);
	for (int i = 0; i < 4; i++) { snprintf(want[i], sizeof want[i], "%s:I", tags[i]); args[n++] = want[i]; }
	args[n] = NULL;
	execv(LOGCAT, (char **) args);
	_exit(1);
}

int main(int argc, char **argv) {
	char line[1024];
	size_t len = 0;
	int log[2], none, status, heard = 0;
	pid_t pid;

	if (argc != 2 || !*argv[1] || strspn(argv[1], "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789._") != strlen(argv[1])) return 2;
	/* Away from the helper, which ends when nothing needs it. */
	if ((pid = fork())) return pid < 0;
	setsid();
	signal(SIGPIPE, SIG_IGN);
	if ((none = open("/dev/null", O_RDWR)) < 0 || dup2(none, 0) < 0 || dup2(none, 2) < 0) return 1;
	if (none > 2) close(none);
	if (pipe2(log, O_CLOEXEC) || fcntl(1, F_SETFL, O_NONBLOCK) || (pid = follow_log(log[1])) < 0) return 1;
	close(log[1]);

	struct pollfd on[2] = {{log[0], POLLIN, 0}, {1, 0, 0}};
	for (;;) {
		if (poll(on, 2, -1) < 0) { if (errno == EINTR) continue; break; }
		/* Nobody reads any more. */
		if (on[1].revents) break;
		if (!on[0].revents) continue;
		char got[2048];
		ssize_t r = read(log[0], got, sizeof got);
		if (r <= 0) break;
		int said = 0;
		for (ssize_t i = 0; i < r; i++) {
			if (got[i] != '\n') { if (len < sizeof line - 1) line[len++] = got[i]; continue; }
			line[len] = 0; len = 0;
			if (!strncmp(line, "I/", 2) && !heard) said = heard = 1;
			said |= matters(line, argv[1]);
		}
		/* Full means that enough was said already. */
		if (said && write(1, "!", 1) < 0 && errno != EAGAIN) break;
	}
	kill(pid, SIGKILL);
	waitpid(pid, &status, 0);
	return 0;
}
