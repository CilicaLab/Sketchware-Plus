package sketchware.plus.git;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.ResetCommand;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.ProgressMonitor;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.FetchResult;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import sketchware.plus.utility.FileUtil;

/**
 * Handles all local and remote Git operations via Eclipse JGit with strict null safety.
 */
public class JGitEngine {

    public interface GitProgressListener {
        void onProgress(String taskName, int completed, int totalWork);
    }

    public static class SimpleProgressMonitor implements ProgressMonitor {
        private final GitProgressListener listener;
        private String currentTask = "";
        private int totalWork = 0;
        private int completedWork = 0;

        public SimpleProgressMonitor(GitProgressListener listener) {
            this.listener = listener;
        }

        @Override
        public void start(int totalTasks) {}

        @Override
        public void beginTask(String title, int totalWork) {
            this.currentTask = title != null ? title : "";
            this.totalWork = totalWork;
            this.completedWork = 0;
            if (listener != null) {
                listener.onProgress(currentTask, completedWork, totalWork);
            }
        }

        @Override
        public void update(int completed) {
            this.completedWork += completed;
            if (listener != null) {
                listener.onProgress(currentTask, completedWork, totalWork);
            }
        }

        @Override
        public void endTask() {
            if (listener != null) {
                listener.onProgress(currentTask, totalWork > 0 ? totalWork : completedWork, totalWork);
            }
        }

        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public void showDuration(boolean enabled) {}
    }

    public static class GitFileStatus {
        public final String path;
        public final String statusType; // "MODIFIED", "ADDED", "DELETED", "UNTRACKED"
        public boolean selected = true;

        public GitFileStatus(String path, String statusType) {
            this.path = path != null ? path : "";
            this.statusType = statusType != null ? statusType : "MODIFIED";
            this.selected = true;
        }
    }

    public static class CommitInfo {
        public final String hash;
        public final String shortMessage;
        public final String fullMessage;
        public final String authorName;
        public final long commitTimeSec;

        public CommitInfo(String hash, String shortMessage, String fullMessage, String authorName, long commitTimeSec) {
            this.hash = hash != null ? hash : "";
            this.shortMessage = shortMessage != null ? shortMessage : "";
            this.fullMessage = fullMessage != null ? fullMessage : "";
            this.authorName = authorName != null ? authorName : "Unknown";
            this.commitTimeSec = commitTimeSec;
        }
    }

    public static boolean isGitRepository(File repoDir) {
        if (repoDir == null || !repoDir.exists()) return false;
        File gitDir = new File(repoDir, ".git");
        return gitDir.exists() && gitDir.isDirectory();
    }

    public static boolean initRepository(File repoDir) throws GitAPIException, IOException {
        if (repoDir == null) return false;
        if (!repoDir.exists()) {
            repoDir.mkdirs();
        }
        try (Git git = Git.init().setDirectory(repoDir).call()) {
            return git != null;
        }
    }

    public static boolean cloneRepository(String remoteUrl, File targetDir, String token, ProgressMonitor monitor) throws GitAPIException {
        if (remoteUrl == null || remoteUrl.isEmpty() || targetDir == null) return false;
        if (!targetDir.exists()) targetDir.mkdirs();

        CredentialsProvider credentials = token != null && !token.isEmpty()
                ? new UsernamePasswordCredentialsProvider(token, "")
                : null;

        org.eclipse.jgit.api.CloneCommand cloneCmd = Git.cloneRepository()
                .setURI(remoteUrl)
                .setDirectory(targetDir)
                .setCredentialsProvider(credentials);

        if (monitor != null) {
            cloneCmd.setProgressMonitor(monitor);
        }

        try (Git git = cloneCmd.call()) {
            return git != null;
        }
    }

    public static List<GitFileStatus> getStatus(File repoDir) throws GitAPIException, IOException {
        List<GitFileStatus> result = new ArrayList<>();
        if (!isGitRepository(repoDir)) return result;

        try (Git git = Git.open(repoDir)) {
            Status status = git.status().call();
            if (status != null) {
                for (String file : status.getModified()) {
                    result.add(new GitFileStatus(file, "MODIFIED"));
                }
                for (String file : status.getAdded()) {
                    result.add(new GitFileStatus(file, "ADDED"));
                }
                for (String file : status.getChanged()) {
                    result.add(new GitFileStatus(file, "MODIFIED"));
                }
                for (String file : status.getUntracked()) {
                    result.add(new GitFileStatus(file, "UNTRACKED"));
                }
                for (String file : status.getMissing()) {
                    result.add(new GitFileStatus(file, "DELETED"));
                }
                for (String file : status.getRemoved()) {
                    result.add(new GitFileStatus(file, "DELETED"));
                }
            }
        }
        return result;
    }

    public static String commit(File repoDir, String message, String authorName, String authorEmail) throws GitAPIException, IOException {
        return commitSelectedFiles(repoDir, null, message, authorName, authorEmail);
    }

    public static String commitSelectedFiles(File repoDir, List<String> selectedFiles, String message, String authorName, String authorEmail) throws GitAPIException, IOException {
        if (repoDir == null) return "";
        if (!isGitRepository(repoDir)) {
            initRepository(repoDir);
        }

        try (Git git = Git.open(repoDir)) {
            if (selectedFiles == null || selectedFiles.isEmpty()) {
                git.add().addFilepattern(".").call();
            } else {
                for (String file : selectedFiles) {
                    File f = new File(repoDir, file);
                    if (f.exists()) {
                        git.add().addFilepattern(file).call();
                    } else {
                        git.rm().addFilepattern(file).call();
                    }
                }
            }

            PersonIdent author = new PersonIdent(
                    authorName != null && !authorName.isEmpty() ? authorName : "Sketchware Plus User",
                    authorEmail != null && !authorEmail.isEmpty() ? authorEmail : "user@sketchware.plus"
            );

            RevCommit commit = git.commit()
                    .setMessage(message != null ? message : "Update project")
                    .setAuthor(author)
                    .setCommitter(author)
                    .call();

            return commit != null ? commit.getName() : "";
        }
    }

    public static Iterable<PushResult> push(File repoDir, String remoteUrl, String token, String branchName) throws GitAPIException, IOException {
        return push(repoDir, remoteUrl, token, branchName, null);
    }

    public static Iterable<PushResult> push(File repoDir, String remoteUrl, String token, String branchName, ProgressMonitor monitor) throws GitAPIException, IOException {
        if (repoDir == null || remoteUrl == null || remoteUrl.isEmpty()) return new ArrayList<>();
        try (Git git = Git.open(repoDir)) {
            CredentialsProvider credentials = token != null && !token.isEmpty()
                    ? new UsernamePasswordCredentialsProvider(token, "")
                    : null;
            String targetBranch = branchName != null && !branchName.isEmpty() ? branchName : "main";

            org.eclipse.jgit.api.PushCommand pushCmd = git.push()
                    .setRemote(remoteUrl)
                    .setCredentialsProvider(credentials)
                    .add(targetBranch);

            if (monitor != null) {
                pushCmd.setProgressMonitor(monitor);
            }

            Iterable<PushResult> results = pushCmd.call();
            if (results != null) {
                Repository repo = git.getRepository();
                ObjectId head = repo.resolve("HEAD");
                if (head != null) {
                    try {
                        org.eclipse.jgit.lib.RefUpdate ru = repo.updateRef("refs/remotes/origin/" + targetBranch);
                        ru.setNewObjectId(head);
                        ru.setForceUpdate(true);
                        ru.update();
                    } catch (Exception ignored) {}
                }
            }
            return results;
        }
    }

    public static FetchResult fetch(File repoDir, String remoteUrl, String token) throws GitAPIException, IOException {
        return fetch(repoDir, remoteUrl, token, null);
    }

    public static FetchResult fetch(File repoDir, String remoteUrl, String token, ProgressMonitor monitor) throws GitAPIException, IOException {
        if (repoDir == null) return null;
        try (Git git = Git.open(repoDir)) {
            CredentialsProvider credentials = token != null && !token.isEmpty()
                    ? new UsernamePasswordCredentialsProvider(token, "")
                    : null;

            org.eclipse.jgit.api.FetchCommand fetchCmd = git.fetch()
                    .setRemote(remoteUrl != null ? remoteUrl : "origin")
                    .setCredentialsProvider(credentials);

            if (monitor != null) {
                fetchCmd.setProgressMonitor(monitor);
            }

            return fetchCmd.call();
        }
    }

    public static boolean pull(File repoDir, String remoteUrl, String token, String branchName) throws GitAPIException, IOException {
        return pull(repoDir, remoteUrl, token, branchName, null);
    }

    public static boolean pull(File repoDir, String remoteUrl, String token, String branchName, ProgressMonitor monitor) throws GitAPIException, IOException {
        if (repoDir == null) return false;
        try (Git git = Git.open(repoDir)) {
            CredentialsProvider credentials = token != null && !token.isEmpty()
                    ? new UsernamePasswordCredentialsProvider(token, "")
                    : null;
            String targetBranch = branchName != null && !branchName.isEmpty() ? branchName : "main";

            org.eclipse.jgit.api.PullCommand pullCmd = git.pull()
                    .setRemote(remoteUrl != null ? remoteUrl : "origin")
                    .setRemoteBranchName(targetBranch)
                    .setCredentialsProvider(credentials);

            if (monitor != null) {
                pullCmd.setProgressMonitor(monitor);
            }

            pullCmd.call();

            Repository repo = git.getRepository();
            ObjectId head = repo.resolve("HEAD");
            if (head != null) {
                try {
                    org.eclipse.jgit.lib.RefUpdate ru = repo.updateRef("refs/remotes/origin/" + targetBranch);
                    ru.setNewObjectId(head);
                    ru.setForceUpdate(true);
                    ru.update();
                } catch (Exception ignored) {}
            }

            return true;
        }
    }

    public static boolean rollbackFiles(File repoDir, List<String> selectedFiles) throws GitAPIException, IOException {
        if (!isGitRepository(repoDir) || selectedFiles == null || selectedFiles.isEmpty()) return false;

        try (Git git = Git.open(repoDir)) {
            Status status = git.status().call();
            for (String file : selectedFiles) {
                File target = new File(repoDir, file);
                try {
                    git.reset().addPath(file).call();
                } catch (Exception ignored) {}

                if (status.getUntracked().contains(file) || status.getAdded().contains(file)) {
                    if (target.exists()) {
                        FileUtil.deleteFile(target.getAbsolutePath());
                    }
                } else {
                    git.checkout().setStartPoint("HEAD").addPath(file).call();
                }
            }
            return true;
        }
    }

    public static boolean resetHard(File repoDir) throws GitAPIException, IOException {
        if (!isGitRepository(repoDir)) return false;
        try (Git git = Git.open(repoDir)) {
            git.reset().setMode(ResetCommand.ResetType.HARD).call();
            try {
                git.clean().setCleanDirectories(true).call();
            } catch (Exception ignored) {}
            return true;
        }
    }

    public static List<CommitInfo> getUnpushedCommits(File repoDir, String branchName) throws GitAPIException, IOException {
        List<CommitInfo> list = new ArrayList<>();
        if (!isGitRepository(repoDir)) return list;

        try (Git git = Git.open(repoDir)) {
            Repository repo = git.getRepository();
            String branch = branchName != null && !branchName.isEmpty() ? branchName : repo.getBranch();
            if (branch == null) branch = "main";

            ObjectId head = repo.resolve("HEAD");
            if (head == null) return list;

            ObjectId remoteHead = repo.resolve("refs/remotes/origin/" + branch);
            if (remoteHead == null) {
                return list;
            }

            if (remoteHead.equals(head)) {
                return list;
            }

            org.eclipse.jgit.api.LogCommand logCmd = git.log().add(head).not(remoteHead);
            Iterable<RevCommit> commits = logCmd.call();
            if (commits != null) {
                for (RevCommit commit : commits) {
                    if (commit != null) {
                        list.add(new CommitInfo(
                                commit.getName(),
                                commit.getShortMessage(),
                                commit.getFullMessage(),
                                commit.getAuthorIdent() != null ? commit.getAuthorIdent().getName() : "Unknown",
                                commit.getCommitTime()
                        ));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static List<CommitInfo> getCommitHistory(File repoDir, int maxCount) throws GitAPIException, IOException {
        List<CommitInfo> list = new ArrayList<>();
        if (!isGitRepository(repoDir)) return list;

        try (Git git = Git.open(repoDir)) {
            Iterable<RevCommit> commits = git.log().setMaxCount(maxCount > 0 ? maxCount : 50).call();
            if (commits != null) {
                for (RevCommit commit : commits) {
                    if (commit != null) {
                        list.add(new CommitInfo(
                                commit.getName(),
                                commit.getShortMessage(),
                                commit.getFullMessage(),
                                commit.getAuthorIdent() != null ? commit.getAuthorIdent().getName() : "Unknown",
                                commit.getCommitTime()
                        ));
                    }
                }
            }
        }
        return list;
    }

    public static List<String> getBranches(File repoDir) throws GitAPIException, IOException {
        List<String> branchNames = new ArrayList<>();
        if (!isGitRepository(repoDir)) return branchNames;

        try (Git git = Git.open(repoDir)) {
            List<Ref> refs = git.branchList().call();
            if (refs != null) {
                for (Ref ref : refs) {
                    if (ref != null) {
                        branchNames.add(Repository.shortenRefName(ref.getName()));
                    }
                }
            }
        }
        return branchNames;
    }

    public static String getCurrentBranch(File repoDir) {
        if (!isGitRepository(repoDir)) return "main";
        try (Git git = Git.open(repoDir)) {
            Repository repo = git.getRepository();
            String branch = repo.getBranch();
            return branch != null && !branch.isEmpty() ? branch : "main";
        } catch (Exception e) {
            return "main";
        }
    }

    public static boolean createBranch(File repoDir, String branchName, boolean checkout) throws GitAPIException, IOException {
        if (!isGitRepository(repoDir) || branchName == null || branchName.isEmpty()) return false;

        try (Git git = Git.open(repoDir)) {
            git.branchCreate().setName(branchName).call();
            if (checkout) {
                git.checkout().setName(branchName).call();
            }
            return true;
        }
    }

    public static boolean checkoutBranch(File repoDir, String branchName) throws GitAPIException, IOException {
        if (!isGitRepository(repoDir) || branchName == null || branchName.isEmpty()) return false;

        try (Git git = Git.open(repoDir)) {
            git.checkout().setName(branchName).call();
            return true;
        }
    }
}
