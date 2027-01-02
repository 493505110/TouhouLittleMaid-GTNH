# 本地资源包

外部模型、坐垫和语音包支持本地文件夹或 ZIP。将资源包放入游戏目录的 `tlm_custom_pack/`，
启动客户端或按 `F3+T` 重载资源。

## 外部语音包

以下示例使用上游语音包格式。

```text
tlm_custom_pack/my_voice_pack/
  assets/my_voice/maid_sound.json
  assets/my_voice/sounds/maid/mode/idle0.ogg
  assets/my_voice/sounds/maid/ai/hurt0.ogg
  assets/my_voice/sounds/maid/environment/morning0.ogg
```

`maid_sound.json` 至少包含包名，例如：

```json
{
  "pack_name": "我的语音包",
  "author": ["资源包作者"],
  "description": "语音包说明"
}
```

`my_voice` 是语音包 ID，使用 1–64 个小写英文字母、数字、下划线、连字符或点。
声音文件名使用上游事件名，可不带编号或追加数字，如 `idle.ogg`、`idle0.ogg`、`idle1.ogg`。
工作语音等缺省声音沿用上游的复用规则。ZIP 的根目录直接放置 `assets/`。
玩家造成伤害时优先播放 `ai/hurt_player` 系列录音。缺少专用录音时改用同包的 `ai/hurt`，两者都没有时保持静音。

启动游戏或按 `F3+T` 重载资源后，在女仆语音页浏览和试听，再点击「应用语音包」保存选择。
页面显示包信息、动态图标和全部声音的分页试听，资源重载后会更新已打开的页面。语音包由每个客户端安装，
专用服务端保存并同步所选 ID；没有安装对应包的客户端保持静音。
