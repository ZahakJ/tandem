/*
 * letgo: the start of Tandem's helper (access/Helper.kt, docs/DEVICE-ACCESS.md). The handheld's maker's service runs
 * it as root; it gives up root, or for the helper's root part all that part doesn't need, and only then becomes the
 * helper's program, out of the same installed app. One thread, no input but its three words, and any step that fails
 * ends it. The helper reads back from the kernel that nothing was kept (access/Rights.kt).
 *
 *   libaccess.so <s|r> <user> <token>
 */
#define _GNU_SOURCE
#include <fcntl.h>
#include <grp.h>
#include <linux/capability.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/prctl.h>
#include <sys/resource.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <unistd.h>

#define SHELL 2000
#define LIB "/lib/arm64/libaccess.so"
#define LABEL "u:r:shell:s0"
/* Android puts "-" and 24 letters after an app's id in its folder's name. */
#define TAIL 25

/* Where Android looks for its programs. */
#define PATHS "PATH=/product/bin:/apex/com.android.runtime/bin:/apex/com.android.art/bin:/system_ext/bin:/system/bin:/system/xbin:/odm/bin:/vendor/bin:/vendor/xbin"
#ifndef __NR_close_range
#define __NR_close_range 436
#endif

extern char **environ;

/* As in Rights.kt: what the shell user has and Tandem's commands need. */
static const gid_t groups[] = {1004, 1007, 1015, 1028, 1078, 1079, 3009, 3011};
/* The root part's one group: readproc, to see whose a process is before it is paused. */
static const gid_t looks[] = {3009};
/* What the root part keeps: chown, dac_override, dac_read_search, fowner, fsetid, kill. */
#define KEPT 0x3fu

static void fail(const char *what) {
	perror(what);
	_exit(1);
}

/* Every file the service had open, to the last possible number. */
static void shut(void) {
	struct rlimit most;
	rlim_t i;

	if (!syscall(__NR_close_range, 3u, ~0u, 0u)) return;
	/* A kernel from before 5.9. */
	if (getrlimit(RLIMIT_NOFILE, &most)) fail("limit");
	for (i = 3; i < (most.rlim_max < 1 << 20 ? most.rlim_max : 1 << 20); i++) close((int) i);
}

/* Of the service's environment only what Android's own programs are started with. */
static int needed(const char *e) {
	static const char *const names[] = {"ANDROID_ROOT=", "ANDROID_DATA=", "ANDROID_ART_ROOT=", "ANDROID_I18N_ROOT=", "ANDROID_TZDATA_ROOT=",
		"ANDROID_ASSETS=", "ANDROID_STORAGE=", "EXTERNAL_STORAGE=", "BOOTCLASSPATH=", "DEX2OATBOOTCLASSPATH=", "SYSTEMSERVERCLASSPATH="};
	for (size_t i = 0; i < sizeof names / sizeof *names; i++) if (!strncmp(e, names[i], strlen(names[i]))) return 1;
	return 0;
}

int main(int argc, char **argv) {
	char dir[PATH_MAX], class[PATH_MAX + 32], path[PATH_MAX + 48], name[256], *app, *env[24], **e;
	size_t len, kept;
	ssize_t n;
	int shell, cap, fd;
	struct __user_cap_header_struct head = {_LINUX_CAPABILITY_VERSION_3, 0};
	struct __user_cap_data_struct caps[2] = {{0, 0, 0}, {0, 0, 0}};

	if (argc != 4 || (strcmp(argv[1], "s") && strcmp(argv[1], "r"))) {
		fputs("not for use by hand\n", stderr);
		return 2;
	}
	shell = argv[1][0] == 's';

	/* The app this program was installed with. */
	n = readlink("/proc/self/exe", dir, sizeof dir - 1);
	if (n < 0) fail("exe");
	dir[n] = 0;
	len = strlen(LIB);
	if (strncmp(dir, "/data/app/", 10) || (size_t) n <= len || strcmp(dir + n - len, LIB)) {
		fputs("not installed\n", stderr);
		return 2;
	}
	dir[n - len] = 0;
	app = strrchr(dir, '/') + 1;
	kept = strlen(app);
	if (kept <= TAIL || app[kept - TAIL] != '-') {
		fputs("not where Android installs apps\n", stderr);
		return 2;
	}
	snprintf(name, sizeof name, "--nice-name=%.*s.access%s", (int) (kept - TAIL), app, shell ? "" : ".root");
	snprintf(class, sizeof class, "%s/base.apk", dir);

	umask(077);
	if (chdir("/")) fail("chdir");
	shut();

	/* Nothing started from here can ever get back what goes now. */
	for (cap = 0; prctl(PR_CAPBSET_READ, cap, 0, 0, 0) >= 0; cap++)
		if ((shell || cap >= 32 || !(KEPT & 1u << cap)) && prctl(PR_CAPBSET_DROP, cap, 0, 0, 0)) fail("bounding set");
	if (prctl(PR_CAP_AMBIENT, PR_CAP_AMBIENT_CLEAR_ALL, 0, 0, 0)) fail("ambient");
	if (shell) {
		if (setgroups(sizeof groups / sizeof *groups, groups)) fail("groups");
		if (setresgid(SHELL, SHELL, SHELL)) fail("gid");
		if (setresuid(SHELL, SHELL, SHELL)) fail("uid");
	} else {
		if (setgroups(1, looks)) fail("groups");
		caps[0].effective = caps[0].permitted = KEPT;
	}
	if (syscall(SYS_capset, &head, caps)) fail("capabilities");
	if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0)) fail("no new privileges");
	if (shell) {
		/* The shell's own label from the next program on. */
		fd = open("/proc/self/attr/exec", O_WRONLY | O_CLOEXEC);
		if (fd < 0 || write(fd, LABEL, sizeof LABEL) != (ssize_t) sizeof LABEL) fail("label");
		close(fd);
	}

	snprintf(path, sizeof path, "CLASSPATH=%s", class);
	env[0] = PATHS;
	env[1] = path;
	for (n = 2, e = environ; *e && (size_t) n < sizeof env / sizeof *env - 1; e++)
		if (needed(*e)) env[n++] = *e;
	env[n] = NULL;
	execve("/system/bin/app_process", (char *[]) {"app_process", "/", name, "io.github.zahakj.tandem.access.Go", argv[1], argv[2], argv[3], NULL}, env);
	fail("app_process");
}
