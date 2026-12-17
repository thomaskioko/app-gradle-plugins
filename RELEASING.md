# Releasing

## Quick Release

1. Update `CHANGELOG.md` with the technical entries for the new version
2. Write the release notes, a short summary in plain words, in a draft GitHub Release:
   ```bash
   gh release create v1.0.0 --draft --title v1.0.0 --target main --notes-file notes.md
   ```
3. Create and push a tag:
   ```bash
   git tag -a v1.0.0 -m "Release version 1.0.0"
   git push origin v1.0.0
   ```

The GitHub Actions workflow will automatically:
- Extract the version from the tag
- Fail when no draft release exists for the tag
- Publish to Maven Central. The workflow lists publish tasks per project (see `.github/workflows/publish-release.yml`); when adding a new publishable subproject, add its `publishAndReleaseToMavenCentral` task to that list. There is no automatic discovery.
- Publish the draft GitHub Release with its notes

## Release Checklist

- [ ] Update CHANGELOG.md with new version section (format: `## X.Y.Z`)
- [ ] Create the draft GitHub Release `vX.Y.Z` with the short release notes
- [ ] Commit all changes to main branch
- [ ] Create annotated version tag (e.g., `v1.0.0`)
- [ ] Push tag to GitHub
- [ ] Verify GitHub Actions workflow completes successfully
- [ ] Verify the GitHub Release was published with its notes

## Version Format

We follow [Semantic Versioning](https://semver.org/):

- **Major**: `v2.0.0` - Breaking changes
- **Minor**: `v1.1.0` - New features, backward compatible
- **Patch**: `v1.0.1` - Bug fixes, backward compatible

## CHANGELOG Format

CHANGELOG.md is the technical record of each version. The GitHub Release holds a short summary of it instead. Use this format for a section:

```markdown
## 1.0.0

- Feature: Added support for XYZ
- Fix: Resolved issue with ABC
- Breaking: Removed deprecated method DEF

## 0.2.0

...
```

The release notes use the headings New, Enhancements, Fixes and Changes, with a bold area tag such as **[plugins]** at the start of each point.

