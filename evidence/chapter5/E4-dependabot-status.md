# Dependabot 配置状态

配置文件：`.github/dependabot.yml`

已配置：

- Maven 与 GitHub Actions 两个生态；
- Maven 每周检查，GitHub Actions 每月检查；
- Maven 最多同时打开 5 个 PR，Actions 最多 2 个；
- minor 与 patch 更新分组；
- 暂不自动升级 semver-major。

当前结果：仓库尚未配置 GitHub 远程地址，因此没有产生真实 Dependabot PR。本材料只证明配置已完成，不把“首次自动 PR”写成已完成。

后续动作：推送仓库后确认 Dependabot 已启用，等待首个 PR，按 CI 结果选择合并、暂缓或关闭，并把 PR 链接补入报告。
