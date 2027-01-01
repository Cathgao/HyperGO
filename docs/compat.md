# 应用版本兼容

HyperOS 的系统软件各自更新，和系统版本没有固定关系：同一个系统上可能是新版小爱配旧版手机管家，反过来也一样。所以这里**只看应用自己的版本号**，不看系统版本。

系统应用的代码大多被混淆过，同一个方法在每个版本里都叫不同的名字，比如 AI 引擎里的同一个方法在 4.13.8 叫 `l69.J`，在 4.13.12 叫 `sa9.J`。要找到它们，全靠 `app/src/main/java/com/eggfine/hypergo/hook/compat` 这一处。

## 规则

1. 会改名的东西一律写在 `hook/compat` 里，功能代码只写 `XxxTargets.某某.find(classLoader)`，不出现混淆后的名字。
2. **旧写法只增不删。** 新版本找不到时，在旁边加一条新的，旧的标上到哪个版本为止。很多人不更新，旧版本要一直能用。
3. 运行时不判断版本，所有写法按顺序试，先对上的先用。版本号只用来说明每条写法是为谁留的。
4. 光有名字不算数。混淆名在别的版本里可能是另一个方法，所以还要核对参数和返回类型。

## 一条查找长什么样

```kotlin
/** Whether there is an app for this kind of text. */
val hasAppForKind = method("aicr_copy_type_ready", BOOLEAN, listOf(CONTEXT, INT)) {
    like(upTo("4.13.8")) { nextTo(openCopiedLink); strings("com.taobao.taobao", "com.dragon.read") }
    like(since("4.13.12")) { nextTo(openCopiedLink); fields("PACKAGE_NAME_TAOBAO") }
    build("4.13.8", "l69", "J")
}
```

| 写法 | 意思 | 什么时候用 |
| --- | --- | --- |
| `name` | 真实名字 | 没被混淆的类和方法，最先试 |
| `like` | 按内容找：用到的文字、数字、调用了什么 | 首选，换版本后多半还能用 |
| `search` | `like` 说不清时自己写 | 少用 |
| `build` | 某一个版本里的混淆名 | 最后的退路 |
| `absent` | 这个版本里没有，并写明原因 | 功能本身被去掉时 |

`upTo` 和 `since` 限定版本，不写就是所有版本。`Span.UNSEEN` 留给手上没有安装包的版本。

## 应用更新后怎么做

1. 把手机上的新版本收进归档，已有的会自动跳过：

   ```
   python tools/compat/archive.py
   ```

   安装包放在 `_refs/apps`，属于小米，不进仓库。应用的版本号没变但代码变了（跟着系统走的那些），会在版本号后面加上系统版本，比如 `17 OS4.0.10`。

2. 编译调试包，然后核对。需要一台设备或模拟器，任何安卓版本都行，不会安装任何东西：

   ```
   python tools/compat/check.py
   ```

   它把所有开关打开，让每个功能在每个应用的每个版本里找一遍，每条写法也单独试一遍。

   | 输出 | 意思 |
   | --- | --- |
   | `LOST` | 以前能找到的现在找不到，这是改坏了 |
   | `WRONG … is not found by` | 某条写法在它负责的版本里失效 |
   | `WRONG … but … finds` | 两条写法找到的不是同一个东西，有一条是错的 |
   | `WRONG … not among the versions` | 新版本还没写进 `AppTargets(...)` |

3. 把新版本加进对应的 `AppTargets(...)`，给失效的查找补一条 `since(...)`，旧的加上 `upTo(...)`。
4. 全部通过后记录结果：

   ```
   python tools/compat/check.py --write
   ```

结果在 `app/src/test/resources/compat`，每个应用一个文件，写着每个版本里每样东西叫什么、靠哪条写法找到。排查问题时也可以直接查它。

## 没混淆的名字

系统界面、系统框架里的大多数类、方法、字段没有混淆，功能代码直接写名字，写错或被系统改掉时不会报错，只是没有效果。这些名字由 `names.py` 核对，不需要手机，也不用编译，约一分钟：

```
python tools/compat/names.py            列出哪个文件哪一行的哪个名字，在哪个版本里没有
python tools/compat/names.py --write    把名字和所在版本记到 app/src/test/resources/system_names/names.txt
```

系统更新后先用 `archive.py` 收进新版本，再跑它，`MISSING` 就是会失效的地方。

`SystemNamesTest` 每次编译都会核对：代码里出现清单没有的名字，或最新版本已经没有的名字，测试会失败并指出是哪一个。处理办法：

1. 名字是对的：跑 `names.py --write`，把清单一起提交。
2. 故意写的，比如旧系统的后备写法、不在归档里的模块：在同目录的 `exempt.txt` 加一行，写明文件、种类、名字和理由。代码不再用到时，这一行也要删，否则测试失败。

`patterns.txt` 是从代码里认出名字的规则，脚本和测试共用。新加了包装函数（把名字当参数传进去再查找）时，在这里补一条。运行时才拼出来的名字认不出来，不会报错，也就没有核对到。清单只有名字，不包含系统的代码。

除了应用，`archive.py` 还收系统的几个 jar。窗口和单手模式在 `Miui-WindowManager-Shell.jar`，电话相关的在几个 `telephony-common.jar`。以前的归档不用重做，从同一版本的固件里取出这几个文件放进一个文件夹就能补上：

```
python tools/compat/archive.py --from 文件夹 --system OS4.0.10
```

## 防止误删

`CompatLedgerTest` 每次编译都会拿代码和这份记录对照。删掉或改掉某个版本还需要的写法，测试会失败，并指出是哪个应用的哪个版本。确实要改时，先用 `check.py` 证明旧版本仍然能找到，再用 `--write` 更新记录；有任何一项丢失时它会拒绝写入，除非加上 `--lose`。

核对只能说明找对了地方，不能说明效果正常，后者仍然要在真机上看。
