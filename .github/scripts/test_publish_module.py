import hashlib
import io
import unittest
from unittest.mock import Mock, patch

import publish_module as sync


REPO = "owner/module"
TAG = "10-Canary_1.5.3"
OLD = "9-Canary_1.5.2"
DIGEST = hashlib.sha256(b"test").hexdigest()


def release(tag):
    return {
        "tag_name": tag, "draft": False, "prerelease": False,
        "assets": [{"name": "test.apk", "content_type": sync.APK_TYPE, "digest": f"sha256:{DIGEST}"}],
    }


class PublishModuleTest(unittest.TestCase):
    def setUp(self):
        output = patch("sys.stdout", new_callable=io.StringIO)
        output.start()
        self.addCleanup(output.stop)
        self.apk = Mock()
        self.apk.name = "test.apk"
        self.apk.read_bytes.return_value = b"test"

    def publish(self):
        return sync.publish(REPO, TAG, "Canary 1.5.3", "owner/source@abc", self.apk)

    def test_wrong_index_order_fails_even_if_github_marks_latest(self):
        items = [release(OLD), release(TAG)]
        with patch.object(sync, "releases", return_value=items), patch.object(sync.time, "sleep"):
            with self.assertRaisesRegex(SystemExit, "would pick 9-.* instead of 10-"):
                self.publish()

    def test_skip_ineligible_releases_and_verify_the_digest(self):
        items = [
            dict(release("13-next"), draft=True),
            dict(release("12-preview"), prerelease=True),
            dict(release("11-not-an-apk"), assets=[]),
            release(TAG), release(OLD),
        ]
        self.assertIsNone(sync.verify(items, TAG, "test.apk", DIGEST))
        self.assertIn("does not match", sync.verify(items, TAG, "test.apk", "wrong"))

    def test_existing_release_does_not_write(self):
        with patch.object(sync, "releases", return_value=[release(TAG), release(OLD)]), \
                patch.object(sync, "api") as api, patch.object(sync.subprocess, "run") as run:
            self.assertEqual(TAG, self.publish())
            api.assert_not_called()
            run.assert_not_called()

    def test_new_version_uses_its_own_commit_and_leaves_main_alone(self):
        with patch.object(sync, "releases", side_effect=[[release(OLD)], [release(TAG), release(OLD)]]), \
                patch.object(sync, "api") as api, patch.object(sync.subprocess, "run") as run:
            api.side_effect = [
                [], {"sha": "parent", "commit": {"tree": {"sha": "tree"}}}, {"sha": "new"}, {},
            ]
            self.assertEqual(TAG, self.publish())
            commit = api.call_args_list[2].kwargs
            self.assertEqual("tree", commit["tree"])
            self.assertEqual("parent", commit["parents[]"])
            self.assertIn(DIGEST, commit["message"])
            api.assert_called_with(f"repos/{REPO}/git/refs", ref=f"refs/tags/{TAG}", sha="new")
            args = run.call_args.args[0]
            self.assertIn("--verify-tag", args)
            self.assertEqual("new", args[args.index("--target") + 1])

    def test_retry_preserves_existing_tag_and_rejects_mismatched_content(self):
        ref = {"ref": f"refs/tags/{TAG}", "object": {"sha": "previous"}}
        commit = {"message": f"Release {TAG}\n\nSource: source\nAPK SHA-256: {DIGEST}"}
        with patch.object(sync, "api", side_effect=[[ref], commit, [ref], commit]):
            self.assertEqual("previous", sync.prepare_tag(REPO, TAG, "source", DIGEST))
            with self.assertRaisesRegex(SystemExit, "Refusing to replace"):
                sync.prepare_tag(REPO, TAG, "source", "other")

    def test_missing_old_version_cannot_displace_a_newer_one(self):
        with patch.object(sync, "releases", return_value=[release("11-Canary_1.5.4")]):
            with self.assertRaisesRegex(SystemExit, "Refusing to promote"):
                self.publish()


if __name__ == "__main__":
    unittest.main()
