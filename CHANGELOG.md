# Changelog

## [Unreleased](https://github.com/aklivity/zilla/tree/HEAD)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.8.5...HEAD)

**Implemented enhancements:**

- a2a-kafka, kafka-a2a: support streaming operations \(messageStream, tasksSubscribe\) [\#3845](https://github.com/aklivity/zilla/issues/3845) ([ankitk-me](https://github.com/ankitk-me))

**Fixed bugs:**

- guard-jwt: engine worker crashes when audience is not configured [\#3844](https://github.com/aklivity/zilla/issues/3844) ([ankitk-me](https://github.com/ankitk-me))

**Closed issues:**

- flyweight-maven-plugin: read template list fields\(\) views through the segment in the SEGMENT flavour [\#3768](https://github.com/aklivity/zilla/issues/3768) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: test the SEGMENT readers for missing field byte lists, variant int24 and union unsigned byte order [\#3770](https://github.com/aklivity/zilla/issues/3770) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: reject expandable buffers in SEGMENT flavour builders [\#3772](https://github.com/aklivity/zilla/issues/3772) ([jfallows](https://github.com/jfallows))
- common-jwt: JWK Set, oct keys and HMAC JWS algorithms [\#3820](https://github.com/aklivity/zilla/issues/3820) ([jfallows](https://github.com/jfallows))
- Model core extension padding cannot depend on the value length [\#3852](https://github.com/aklivity/zilla/issues/3852) ([jfallows](https://github.com/jfallows))
- kafka-a2a remote\_server fetches the request topic with authorization 0 [\#3853](https://github.com/aklivity/zilla/issues/3853) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(common-lang\): add typed unsigned and varint32 readers to MemorySegments [\#3634](https://github.com/aklivity/zilla/pull/3634) ([jfallows](https://github.com/jfallows))
- feat\(common-agrona\): add DirectBufferEx.wrapAdjustmentEx\(\) [\#3635](https://github.com/aklivity/zilla/pull/3635) ([jfallows](https://github.com/jfallows))
- feat\(common-agrona\): address buffer segments through wrapAdjustmentEx\(\) [\#3636](https://github.com/aklivity/zilla/pull/3636) ([jfallows](https://github.com/jfallows))
- feat\(common-json,common-avro,model-avro\): address buffer segments through wrapAdjustmentEx\(\) [\#3640](https://github.com/aklivity/zilla/pull/3640) ([jfallows](https://github.com/jfallows))
- feat\(binding-http,binding-mqtt,binding-mqtt-kafka,binding-llm\): address buffer segments through wrapAdjustmentEx\(\) [\#3641](https://github.com/aklivity/zilla/pull/3641) ([jfallows](https://github.com/jfallows))
- feat\(common-agrona\): check bounds explicitly in UnsafeBufferEx bulk operations [\#3642](https://github.com/aklivity/zilla/pull/3642) ([jfallows](https://github.com/jfallows))
- feat\(common-agrona\): expose the GLOBAL segment from UnsafeBufferEx.Native behind a flag [\#3643](https://github.com/aklivity/zilla/pull/3643) ([jfallows](https://github.com/jfallows))
- build: run the whole build once with the global native segment [\#3644](https://github.com/aklivity/zilla/pull/3644) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): add an accessor option [\#3645](https://github.com/aklivity/zilla/pull/3645) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): generate a segment-flavor base flyweight [\#3650](https://github.com/aklivity/zilla/pull/3650) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read fixed-size struct fields through the segment [\#3651](https://github.com/aklivity/zilla/pull/3651) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): build the octets value view lazily in the segment flavor [\#3652](https://github.com/aklivity/zilla/pull/3652) ([jfallows](https://github.com/jfallows))
- feat\(binding-echo\): generate the stream frames with the SEGMENT accessor [\#3653](https://github.com/aklivity/zilla/pull/3653) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): write fixed-size struct fields through the segment [\#3654](https://github.com/aklivity/zilla/pull/3654) ([jfallows](https://github.com/jfallows))
- feat\(engine\): generate the stream frames with the SEGMENT accessor [\#3655](https://github.com/aklivity/zilla/pull/3655) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read string8 through the segment [\#3659](https://github.com/aklivity/zilla/pull/3659) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read string16 and string32 through the segment [\#3660](https://github.com/aklivity/zilla/pull/3660) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read the variable-length integers through the segment [\#3661](https://github.com/aklivity/zilla/pull/3661) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read bounded octets and varstring through the segment [\#3662](https://github.com/aklivity/zilla/pull/3662) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read arrays through the segment [\#3663](https://github.com/aklivity/zilla/pull/3663) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read maps through the segment [\#3664](https://github.com/aklivity/zilla/pull/3664) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read lists through the segment [\#3665](https://github.com/aklivity/zilla/pull/3665) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read generated lists through the segment [\#3666](https://github.com/aklivity/zilla/pull/3666) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read struct integer arrays through the segment [\#3667](https://github.com/aklivity/zilla/pull/3667) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read enums through the segment [\#3668](https://github.com/aklivity/zilla/pull/3668) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read unions through the segment [\#3669](https://github.com/aklivity/zilla/pull/3669) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read variants through the segment [\#3670](https://github.com/aklivity/zilla/pull/3670) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): hash flyweights through the segment [\#3671](https://github.com/aklivity/zilla/pull/3671) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): copy octets through the segment [\#3681](https://github.com/aklivity/zilla/pull/3681) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): write strings through the segment [\#3682](https://github.com/aklivity/zilla/pull/3682) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): write varints, variable length strings and copies through the segment [\#3683](https://github.com/aklivity/zilla/pull/3683) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): write arrays, maps and lists through the segment [\#3684](https://github.com/aklivity/zilla/pull/3684) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): write unions, enums and variants through the segment [\#3685](https://github.com/aklivity/zilla/pull/3685) ([jfallows](https://github.com/jfallows))
- feat\(binding-tcp\): generate the stream frames and proxy types with the SEGMENT accessor [\#3686](https://github.com/aklivity/zilla/pull/3686) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): generate the stream frames and proxy types with the SEGMENT accessor [\#3687](https://github.com/aklivity/zilla/pull/3687) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): append integer array items through the segment [\#3698](https://github.com/aklivity/zilla/pull/3698) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): generate the stream frames, kafka and mqtt types with the SEGMENT accessor [\#3699](https://github.com/aklivity/zilla/pull/3699) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): generate the stream frames and kafka types with the SEGMENT accessor [\#3704](https://github.com/aklivity/zilla/pull/3704) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): generate the stream frames and http types with the SEGMENT accessor [\#3705](https://github.com/aklivity/zilla/pull/3705) ([jfallows](https://github.com/jfallows))
- feat\(binding-tls\): generate the tls and proxy types with the SEGMENT accessor [\#3725](https://github.com/aklivity/zilla/pull/3725) ([jfallows](https://github.com/jfallows))
- feat\(incubator\): generate the types of amqp, pgsql, pgsql-kafka, risingwave, command-dump, command-log with the SEGMENT accessor [\#3726](https://github.com/aklivity/zilla/pull/3726) ([jfallows](https://github.com/jfallows))
- feat\(catalog\): generate the core types with the SEGMENT accessor [\#3727](https://github.com/aklivity/zilla/pull/3727) ([jfallows](https://github.com/jfallows))
- feat\(guard\): generate the core types with the SEGMENT accessor [\#3728](https://github.com/aklivity/zilla/pull/3728) ([jfallows](https://github.com/jfallows))
- feat\(exporter\): generate the core types with the SEGMENT accessor [\#3729](https://github.com/aklivity/zilla/pull/3729) ([jfallows](https://github.com/jfallows))
- feat\(metrics\): generate the core types with the SEGMENT accessor [\#3730](https://github.com/aklivity/zilla/pull/3730) ([jfallows](https://github.com/jfallows))
- feat\(model\): generate the core types with the SEGMENT accessor [\#3731](https://github.com/aklivity/zilla/pull/3731) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): generate the llm types with the SEGMENT accessor [\#3732](https://github.com/aklivity/zilla/pull/3732) ([jfallows](https://github.com/jfallows))
- feat\(binding-ws\): generate the core, http and ws types with the SEGMENT accessor [\#3733](https://github.com/aklivity/zilla/pull/3733) ([jfallows](https://github.com/jfallows))
- feat\(binding-sse\): generate the core, http and sse types with the SEGMENT accessor [\#3734](https://github.com/aklivity/zilla/pull/3734) ([jfallows](https://github.com/jfallows))
- feat\(binding-http-kafka\): generate the http and kafka types with the SEGMENT accessor [\#3735](https://github.com/aklivity/zilla/pull/3735) ([jfallows](https://github.com/jfallows))
- feat\(binding-sse-kafka\): generate the sse and kafka types with the SEGMENT accessor [\#3736](https://github.com/aklivity/zilla/pull/3736) ([jfallows](https://github.com/jfallows))
- feat\(binding-grpc\): generate the core, http, grpc and protocol types with the SEGMENT accessor [\#3737](https://github.com/aklivity/zilla/pull/3737) ([jfallows](https://github.com/jfallows))
- feat\(binding-fan\): generate the stream frames and fan, filesystem, http-filesystem, asyncapi and openapi types with the SEGMENT accessor [\#3738](https://github.com/aklivity/zilla/pull/3738) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): generate the mcp types with the SEGMENT accessor [\#3739](https://github.com/aklivity/zilla/pull/3739) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka-grpc\): generate the grpc and kafka types with the SEGMENT accessor [\#3740](https://github.com/aklivity/zilla/pull/3740) ([jfallows](https://github.com/jfallows))
- feat\(binding-grpc-kafka\): generate the grpc and kafka types with the SEGMENT accessor [\#3741](https://github.com/aklivity/zilla/pull/3741) ([jfallows](https://github.com/jfallows))
- feat\(specs\): generate the binding A-K spec types with the SEGMENT accessor [\#3742](https://github.com/aklivity/zilla/pull/3742) ([jfallows](https://github.com/jfallows))
- feat\(specs\): generate the binding M-W spec types with the SEGMENT accessor [\#3743](https://github.com/aklivity/zilla/pull/3743) ([jfallows](https://github.com/jfallows))
- feat\(specs\): generate the catalog, guard, exporter, metrics, model and engine spec types with the SEGMENT accessor [\#3744](https://github.com/aklivity/zilla/pull/3744) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): read template list fields views through the segment [\#3769](https://github.com/aklivity/zilla/pull/3769) ([jfallows](https://github.com/jfallows))
- test\(flyweight-maven-plugin\): read missing field byte lists, int24 variants and unsigned unions through the segment [\#3771](https://github.com/aklivity/zilla/pull/3771) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): reject expandable buffers in segment builders [\#3773](https://github.com/aklivity/zilla/pull/3773) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): process a SUBSCRIBE received before the session stream has window [\#3818](https://github.com/aklivity/zilla/pull/3818) ([jfallows](https://github.com/jfallows))
- feat\(common-jwt\): oct keys, HMAC JWS algorithms and JWK Sets [\#3821](https://github.com/aklivity/zilla/pull/3821) ([jfallows](https://github.com/jfallows))
- build: restore the a2a and agui modules in the docker image [\#3823](https://github.com/aklivity/zilla/pull/3823) ([jfallows](https://github.com/jfallows))
- fix\(binding-a2a-kafka\): acquire guard credentials before correlating [\#3824](https://github.com/aklivity/zilla/pull/3824) ([jfallows](https://github.com/jfallows))
- feat\(examples\): add a2a.kafka.proxy [\#3826](https://github.com/aklivity/zilla/pull/3826) ([jfallows](https://github.com/jfallows))
- fix\(binding-a2a\): budget the a2a server and client framing in the app window padding [\#3827](https://github.com/aklivity/zilla/pull/3827) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): order the two subscribe streams of the resume scenarios [\#3830](https://github.com/aklivity/zilla/pull/3830) ([jfallows](https://github.com/jfallows))
- ci: list the example directories without a third-party container action [\#3831](https://github.com/aklivity/zilla/pull/3831) ([jfallows](https://github.com/jfallows))
- ci\(examples\): cache the Hugging Face model for the tei embeddings examples [\#3832](https://github.com/aklivity/zilla/pull/3832) ([jfallows](https://github.com/jfallows))
- ci\(examples\): fail the image cache job instead of saving a partial cache [\#3833](https://github.com/aklivity/zilla/pull/3833) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka-a2a\): reconnect the consumer stream after it is lost [\#3834](https://github.com/aklivity/zilla/pull/3834) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): retry JoinGroup on COORDINATOR\_LOAD\_IN\_PROGRESS [\#3835](https://github.com/aklivity/zilla/pull/3835) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka-a2a\): consume on every worker [\#3836](https://github.com/aklivity/zilla/pull/3836) ([jfallows](https://github.com/jfallows))
- fix\(examples\): stop publishing nginx port 443 in http.proxy [\#3838](https://github.com/aklivity/zilla/pull/3838) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): split a node's consumer assignment across its local consumers [\#3839](https://github.com/aklivity/zilla/pull/3839) ([jfallows](https://github.com/jfallows))
- fix\(guard-jwt\): accept a key that does not declare an algorithm [\#3843](https://github.com/aklivity/zilla/pull/3843) ([jfallows](https://github.com/jfallows))
- fix\(guard-jwt\): skip the audience check when no audience is configured [\#3846](https://github.com/aklivity/zilla/pull/3846) ([ankitk-me](https://github.com/ankitk-me))
- build: retry server errors from remote repositories in maven.config [\#3847](https://github.com/aklivity/zilla/pull/3847) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): close client connection when application aborts publish mid payload [\#3849](https://github.com/aklivity/zilla/pull/3849) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): send Metadata v9, ListOffsets v6 and InitProducerId v2 [\#3850](https://github.com/aklivity/zilla/pull/3850) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): send Produce v9 from the kafka client [\#3851](https://github.com/aklivity/zilla/pull/3851) ([jfallows](https://github.com/jfallows))
- fix\(model-core\): size extension padding by value length [\#3854](https://github.com/aklivity/zilla/pull/3854) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka-a2a\): authorize the request topic fetch through the entry [\#3855](https://github.com/aklivity/zilla/pull/3855) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): send Fetch v12 from the kafka client [\#3856](https://github.com/aklivity/zilla/pull/3856) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): send first flexible versions of OffsetFetch, OffsetCommit, AlterConfigs, SaslAuthenticate, DescribeConfigs and FindCoordinator [\#3858](https://github.com/aklivity/zilla/pull/3858) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): send JoinGroup v6, SyncGroup v4, Heartbeat v4 and LeaveGroup v4 from the kafka client [\#3859](https://github.com/aklivity/zilla/pull/3859) ([jfallows](https://github.com/jfallows))
- docs\(binding-kafka\): record the API versions the client sends and the scripts that pin them [\#3860](https://github.com/aklivity/zilla/pull/3860) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): keep the cache fetch fanout offset as last covered from BEGIN [\#3868](https://github.com/aklivity/zilla/pull/3868) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): report merged fetch progress as the next offset after a flush [\#3869](https://github.com/aklivity/zilla/pull/3869) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): treat a consumed record as caught up only at the latest offset [\#3870](https://github.com/aklivity/zilla/pull/3870) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): advance cache group initial sequence by reserved [\#3871](https://github.com/aklivity/zilla/pull/3871) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): retry offset commit and fetch on coordinator not ready [\#3872](https://github.com/aklivity/zilla/pull/3872) ([jfallows](https://github.com/jfallows))
- fix\(engine\): bound stream frames read per duty cycle by default [\#3873](https://github.com/aklivity/zilla/pull/3873) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka-a2a\): order the second consumer stream before the first fetch delivers data [\#3875](https://github.com/aklivity/zilla/pull/3875) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a,binding-agui\): generate the a2a, agui and a2a metrics types with the SEGMENT accessor [\#3877](https://github.com/aklivity/zilla/pull/3877) ([jfallows](https://github.com/jfallows))
- ci: bump the gitflow-changelog events cache key to v4 [\#3878](https://github.com/aklivity/zilla/pull/3878) ([jfallows](https://github.com/jfallows))
- fix\(engine\): await the config watcher before closing the engine [\#3879](https://github.com/aklivity/zilla/pull/3879) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): answer the flexible request versions in the bench broker stub [\#3880](https://github.com/aklivity/zilla/pull/3880) ([jfallows](https://github.com/jfallows))
- refactor\(a2a\): support A2A 1.0 only and align operation names, metrics and kafka options [\#3881](https://github.com/aklivity/zilla/pull/3881) ([jfallows](https://github.com/jfallows))
- refactor\(engine\): drop the encrypted credentials expectation and supply the test vault wrap IV [\#3882](https://github.com/aklivity/zilla/pull/3882) ([jfallows](https://github.com/jfallows))
- build: set the flyweight accessor to SEGMENT in the root pom [\#3883](https://github.com/aklivity/zilla/pull/3883) ([jfallows](https://github.com/jfallows))
- feat\(guard-jwt\): refresh keys fetched from an http\(s\) keys URL [\#3885](https://github.com/aklivity/zilla/pull/3885) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-kafka,binding-kafka-a2a\): support streaming operations over Kafka [\#3890](https://github.com/aklivity/zilla/pull/3890) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): handle push notifications in the server and client bindings [\#3891](https://github.com/aklivity/zilla/pull/3891) ([jfallows](https://github.com/jfallows))
- docs\(runtime\): name values carried between decode steps decodedXxx [\#3893](https://github.com/aklivity/zilla/pull/3893) ([jfallows](https://github.com/jfallows))
- fix\(guard-jwt\): require java.net.http in the module descriptor [\#3918](https://github.com/aklivity/zilla/pull/3918) ([jfallows](https://github.com/jfallows))
- feat\(command\): support delaying exit with zilla.exit.delay [\#3923](https://github.com/aklivity/zilla/pull/3923) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add a no-expiry store time-to-live, test guard lifetimes and an atomic k3po layout publish; assert header absence in kafka spec matchers [\#3924](https://github.com/aklivity/zilla/pull/3924) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a.spec\): add the pushNotification stream and reply-to correlation fields [\#3925](https://github.com/aklivity/zilla/pull/3925) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): own push registrations in the server and deliver pushed events [\#3926](https://github.com/aklivity/zilla/pull/3926) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): pass push reply-to through the proxy and refuse notification streams [\#3927](https://github.com/aklivity/zilla/pull/3927) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): replace the client push carrier with a callback registry [\#3928](https://github.com/aklivity/zilla/pull/3928) ([jfallows](https://github.com/jfallows))
- fix\(binding-a2a-http\): refuse a send that carries a push correlation; cover the push refusals in a2a-http and a2a-openapi [\#3929](https://github.com/aklivity/zilla/pull/3929) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka-a2a\): produce push notifications, extensible options and a credentials protection SPI [\#3930](https://github.com/aklivity/zilla/pull/3930) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-kafka\): consume push notifications, extensible options and a credentials protection SPI [\#3931](https://github.com/aklivity/zilla/pull/3931) ([jfallows](https://github.com/jfallows))
- feat\(examples\): demonstrate push notifications in a2a.proxy, a2a.proxy.jwt and a2a.kafka.proxy [\#3932](https://github.com/aklivity/zilla/pull/3932) ([jfallows](https://github.com/jfallows))
- refactor\(a2a,agui\): require exit or routes, and exit on every route, in the binding schemas [\#3934](https://github.com/aklivity/zilla/pull/3934) ([jfallows](https://github.com/jfallows))
- build: drop the global segment build and check segment addressing statically [\#3935](https://github.com/aklivity/zilla/pull/3935) ([jfallows](https://github.com/jfallows))
- refactor\(a2a,agui\): move the a2a and agui bindings and the a2a metrics out of incubator [\#3936](https://github.com/aklivity/zilla/pull/3936) ([jfallows](https://github.com/jfallows))
- refactor\(config\): check the schema patches in with their spec projects [\#3937](https://github.com/aklivity/zilla/pull/3937) ([jfallows](https://github.com/jfallows))
- build\(examples\): run the a2a and agui examples on 2.9.0-rc12 without the incubator [\#3938](https://github.com/aklivity/zilla/pull/3938) ([jfallows](https://github.com/jfallows))
- fix\(engine, store-memory\): treat a time-to-live beyond no-expiry as never elapsing [\#3939](https://github.com/aklivity/zilla/pull/3939) ([jfallows](https://github.com/jfallows))
- docs\(flyweight-maven-plugin\): correct the Accessor.BUFFER description [\#3940](https://github.com/aklivity/zilla/pull/3940) ([jfallows](https://github.com/jfallows))
- ci\(release\): retry publish steps and rerun them without a Maven redeploy [\#3941](https://github.com/aklivity/zilla/pull/3941) ([jfallows](https://github.com/jfallows))
- build\(examples\): update example client and mock dependencies [\#3944](https://github.com/aklivity/zilla/pull/3944) ([jfallows](https://github.com/jfallows))
- build\(docker\): update base images [\#3945](https://github.com/aklivity/zilla/pull/3945) ([jfallows](https://github.com/jfallows))
- fix\(examples\): regenerate ws.proxy certificates that expired on 2026-12-22 [\#3948](https://github.com/aklivity/zilla/pull/3948) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-kafka, binding-kafka-a2a\): carry agent card operations over Kafka [\#3949](https://github.com/aklivity/zilla/pull/3949) ([jfallows](https://github.com/jfallows))
- fix\(binding-a2a\): authorize cache hydration asynchronously [\#3950](https://github.com/aklivity/zilla/pull/3950) ([jfallows](https://github.com/jfallows))
- feat\(resolver-env\): resolve from an optional environment file [\#3951](https://github.com/aklivity/zilla/pull/3951) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): authorize server requests through guards that acquire asynchronously [\#3952](https://github.com/aklivity/zilla/pull/3952) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui\): generate the agui types with the SEGMENT accessor [\#3842](https://github.com/aklivity/zilla/pull/3842) ([jfallows](https://github.com/jfallows))

## [2.8.5](https://github.com/aklivity/zilla/tree/2.8.5) (2026-12-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.8.4...2.8.5)

**Implemented enhancements:**

- feat\(metrics-a2a\): add a2a metric group over a2a stream extensions [\#3783](https://github.com/aklivity/zilla/issues/3783) ([jfallows](https://github.com/jfallows))
- feat\(command-dump\): add a2a dissector for a2a stream extensions [\#3784](https://github.com/aklivity/zilla/issues/3784) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-a2a.spec\): add a2a stream type, schema patch, config and scripts [\#2825](https://github.com/aklivity/zilla/pull/2825) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): scaffold incubator binding and config modules [\#2826](https://github.com/aklivity/zilla/pull/2826) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): implement server kind with JSON-RPC, SSE streaming and agent card [\#2828](https://github.com/aklivity/zilla/pull/2828) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): implement client kind with card discovery, version dialects and push delivery [\#2829](https://github.com/aklivity/zilla/pull/2829) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-http\): adapt HTTP REST endpoints as A2A skills with embedding-based intent routing [\#2830](https://github.com/aklivity/zilla/pull/2830) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): route a2a proxy by agent and cache agent cards in a store [\#2832](https://github.com/aklivity/zilla/pull/2832) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): serve a discovery meta-agent over cached agent cards with a pluggable search index [\#2833](https://github.com/aklivity/zilla/pull/2833) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-openapi\): generate a composite a2a-http agent from OpenAPI specs [\#2834](https://github.com/aklivity/zilla/pull/2834) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): relay push notifications through a sealed callback token [\#2835](https://github.com/aklivity/zilla/pull/2835) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui\): add agui stream type, spec, config and server binding [\#2850](https://github.com/aklivity/zilla/pull/2850) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui\): add agui client binding [\#2857](https://github.com/aklivity/zilla/pull/2857) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui.spec\): add agent to AguiBeginEx [\#2892](https://github.com/aklivity/zilla/pull/2892) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a.spec\): scaffold spec module and config schema [\#2893](https://github.com/aklivity/zilla/pull/2893) ([jfallows](https://github.com/jfallows))
- test\(binding-a2a\): add task state and status message scenarios [\#2894](https://github.com/aklivity/zilla/pull/2894) ([jfallows](https://github.com/jfallows))
- test\(binding-agui.spec\): add redirect scenarios [\#2895](https://github.com/aklivity/zilla/pull/2895) ([jfallows](https://github.com/jfallows))
- test\(binding-a2a\): add client abort detach scenarios [\#2897](https://github.com/aklivity/zilla/pull/2897) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): report activated extensions on the reply begin [\#2898](https://github.com/aklivity/zilla/pull/2898) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui.spec\): add agui client routes [\#2899](https://github.com/aklivity/zilla/pull/2899) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui.spec\): add agui server routes [\#2900](https://github.com/aklivity/zilla/pull/2900) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): scaffold runtime and conf modules [\#2901](https://github.com/aklivity/zilla/pull/2901) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui\): resolve client routes by agent [\#2903](https://github.com/aklivity/zilla/pull/2903) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui\): handle redirect from the application stream [\#2904](https://github.com/aklivity/zilla/pull/2904) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui\): resolve server routes by path [\#2905](https://github.com/aklivity/zilla/pull/2905) ([jfallows](https://github.com/jfallows))
- test\(binding-agui-a2a.spec\): add request, interrupt, cancel, card and owner scenarios [\#2906](https://github.com/aklivity/zilla/pull/2906) ([jfallows](https://github.com/jfallows))
- test\(binding-agui-a2a.spec\): add lifecycle, text, outcome, status and reset scenarios [\#2907](https://github.com/aklivity/zilla/pull/2907) ([jfallows](https://github.com/jfallows))
- test\(binding-agui\): remove the chain scenarios and ITs [\#2908](https://github.com/aklivity/zilla/pull/2908) ([jfallows](https://github.com/jfallows))
- test\(binding-a2a\): remove the chain scenarios and ITs [\#2909](https://github.com/aklivity/zilla/pull/2909) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): add owner-side state, key hash, compaction decision and affinity redirect [\#2910](https://github.com/aklivity/zilla/pull/2910) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): add the request decoder and the A2A message assembler [\#2911](https://github.com/aklivity/zilla/pull/2911) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): add the agent card parser and the input mode negotiation [\#2912](https://github.com/aklivity/zilla/pull/2912) ([jfallows](https://github.com/jfallows))
- refactor\(binding-a2a\): align decoders with the llm decode loop and JsonParserEx [\#2913](https://github.com/aklivity/zilla/pull/2913) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): map A2A events to AG-UI frames [\#2914](https://github.com/aklivity/zilla/pull/2914) ([jfallows](https://github.com/jfallows))
- refactor\(binding-agui\): align decoders with the llm decode loop and JsonParserEx [\#2915](https://github.com/aklivity/zilla/pull/2915) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): wire the proxy stream between agui and a2a [\#2918](https://github.com/aklivity/zilla/pull/2918) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): cancel the A2A task on run abort [\#2919](https://github.com/aklivity/zilla/pull/2919) ([jfallows](https://github.com/jfallows))
- refactor\(binding-agui-a2a\): decode the request once and assemble from descriptors [\#2928](https://github.com/aklivity/zilla/pull/2928) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): carry the message id and artifact flags in A2aDataEx [\#2929](https://github.com/aklivity/zilla/pull/2929) ([jfallows](https://github.com/jfallows))
- refactor\(binding-agui-a2a\): take the event head from the a2a data extension [\#2930](https://github.com/aklivity/zilla/pull/2930) ([jfallows](https://github.com/jfallows))
- refactor\(binding-a2a\): keep the discovery search build phase in explicit fields [\#2931](https://github.com/aklivity/zilla/pull/2931) ([jfallows](https://github.com/jfallows))
- feat\(examples\): add agui.a2a.proxy, an AG-UI frontend to an A2A agent through agui-a2a [\#2932](https://github.com/aklivity/zilla/pull/2932) ([jfallows](https://github.com/jfallows))
- docs\(binding-agui-a2a\): specify the AG-UI over A2A extension [\#2933](https://github.com/aklivity/zilla/pull/2933) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): emit working status messages as activity [\#2934](https://github.com/aklivity/zilla/pull/2934) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): map agent-originated AG-UI events through the extension [\#2935](https://github.com/aklivity/zilla/pull/2935) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): map frontend tools through the AG-UI extension [\#2937](https://github.com/aklivity/zilla/pull/2937) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): replay history to agents that declare the history feature [\#2938](https://github.com/aklivity/zilla/pull/2938) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): map subagent events through the extension [\#2939](https://github.com/aklivity/zilla/pull/2939) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): persist owner state in an options store [\#2941](https://github.com/aklivity/zilla/pull/2941) ([jfallows](https://github.com/jfallows))
- feat\(binding-agui-a2a\): map A2UI data parts to AG-UI activity events [\#2943](https://github.com/aklivity/zilla/pull/2943) ([jfallows](https://github.com/jfallows))
- feat\(examples\): add a2a.proxy [\#3700](https://github.com/aklivity/zilla/pull/3700) ([jfallows](https://github.com/jfallows))
- feat\(examples\): add a2a.proxy.jwt [\#3701](https://github.com/aklivity/zilla/pull/3701) ([jfallows](https://github.com/jfallows))
- feat\(examples\): add a2a.proxy.discover [\#3702](https://github.com/aklivity/zilla/pull/3702) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-kafka\): add a2a-kafka proxy binding [\#3717](https://github.com/aklivity/zilla/pull/3717) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka-a2a\): add kafka-a2a remote\_server binding [\#3718](https://github.com/aklivity/zilla/pull/3718) ([jfallows](https://github.com/jfallows))
- refactor\(binding-a2a\): remove stateless push seal/unseal relay [\#3719](https://github.com/aklivity/zilla/pull/3719) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): a2a\(server\) owns push webhooks [\#3720](https://github.com/aklivity/zilla/pull/3720) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): own push tasks with a store lease and adopt departed rosters [\#3721](https://github.com/aklivity/zilla/pull/3721) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): resolve push and subscribe operations by agent only [\#3722](https://github.com/aklivity/zilla/pull/3722) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): serve push callbacks for non-streaming agents [\#3723](https://github.com/aklivity/zilla/pull/3723) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): request guard consent from a2a client and hold requests on a2a server [\#3767](https://github.com/aklivity/zilla/pull/3767) ([jfallows](https://github.com/jfallows))
- feat\(examples\): add a2a.openapi.proxy [\#3777](https://github.com/aklivity/zilla/pull/3777) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a-kafka,binding-kafka-a2a\): carry caller credentials across the topic [\#3779](https://github.com/aklivity/zilla/pull/3779) ([jfallows](https://github.com/jfallows))
- feat\(metrics-a2a\): add a2a metric group over a2a stream extensions [\#3786](https://github.com/aklivity/zilla/pull/3786) ([jfallows](https://github.com/jfallows))
- feat\(command-dump\): add a2a dissector for a2a stream extensions [\#3787](https://github.com/aklivity/zilla/pull/3787) ([jfallows](https://github.com/jfallows))
- fix\(a2a\): declare a2a handler stream types for metrics [\#3791](https://github.com/aklivity/zilla/pull/3791) ([jfallows](https://github.com/jfallows))
- feat\(binding-a2a\): config review syntax changes for the a2a bindings [\#3812](https://github.com/aklivity/zilla/pull/3812) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): resume cache produce flushes after the produce stream is reset [\#3814](https://github.com/aklivity/zilla/pull/3814) ([jfallows](https://github.com/jfallows))
- fix\(binding-a2a\): retry a failed agent card hydration instead of negative caching it [\#3817](https://github.com/aklivity/zilla/pull/3817) ([jfallows](https://github.com/jfallows))
- fix\(engine\): reject a begin no binding accepts through the initiator's pending reply [\#3819](https://github.com/aklivity/zilla/pull/3819) ([jfallows](https://github.com/jfallows))
- build: exclude the a2a and agui modules from the docker image [\#3822](https://github.com/aklivity/zilla/pull/3822) ([jfallows](https://github.com/jfallows))

## [2.8.4](https://github.com/aklivity/zilla/tree/2.8.4) (2026-12-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.8.1...2.8.4)

**Implemented enhancements:**

- Wake an idle engine worker when another worker writes to its streams buffer [\#3615](https://github.com/aklivity/zilla/issues/3615) ([jfallows](https://github.com/jfallows))
- common-lang: add SSLEngineEx, a MemorySegment-based, allocation-free API for TLS engines [\#3775](https://github.com/aklivity/zilla/issues/3775) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- flyweight-maven-plugin: union builder octets setters overwrite the kind byte [\#3689](https://github.com/aklivity/zilla/issues/3689) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: Map16FW builder does not pass the byte order to its flyweight [\#3690](https://github.com/aklivity/zilla/issues/3690) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: varuint32 builder writes past maxLimit before checking the limit [\#3691](https://github.com/aklivity/zilla/issues/3691) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: list builder default-null mutator checks the limit with reversed arguments [\#3692](https://github.com/aklivity/zilla/issues/3692) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: varuint32n builder writes past maxLimit before checking the limit [\#3707](https://github.com/aklivity/zilla/issues/3707) ([jfallows](https://github.com/jfallows))
- mqtt: the remaining length of an outbound v5 PUBLISH is 1 byte short when its properties are 128 bytes or more [\#3766](https://github.com/aklivity/zilla/issues/3766) ([bassman2112](https://github.com/bassman2112))

**Closed issues:**

- UnsafeBufferEx: heap ByteBuffer slices with a non-zero arrayOffset expose a misaligned segment [\#3632](https://github.com/aklivity/zilla/issues/3632) ([jfallows](https://github.com/jfallows))
- SafeBuffer segment ignores ByteBuffer.arrayOffset\(\) for heap ByteBuffers [\#3646](https://github.com/aklivity/zilla/issues/3646) ([jfallows](https://github.com/jfallows))
- UnsafeBufferEx.asReadOnly\(\) does not make native-backed buffers read-only [\#3647](https://github.com/aklivity/zilla/issues/3647) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: 24-bit integer fields are read with the wrong sign extension [\#3657](https://github.com/aklivity/zilla/issues/3657) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: lists with a missing field byte do not compile when they have string8 or fixed-size members [\#3672](https://github.com/aklivity/zilla/issues/3672) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: a variant's int24 member does not read back as the builder wrote it on little-endian hosts [\#3673](https://github.com/aklivity/zilla/issues/3673) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: unsigned union members are always read big-endian regardless of the declared byte order [\#3674](https://github.com/aklivity/zilla/issues/3674) ([jfallows](https://github.com/jfallows))
- GrpcFetchProxy double counts reserved and mis-acknowledges the Kafka reply stream [\#3745](https://github.com/aklivity/zilla/issues/3745) ([jfallows](https://github.com/jfallows))
- GrpcKafkaWithProduceResult reads request metadata from a flyweight over the begin frame after the frame is gone [\#3747](https://github.com/aklivity/zilla/issues/3747) ([jfallows](https://github.com/jfallows))
- HTTP/1.1 server does not release its decode slot when a request is reset before the application opens its window [\#3754](https://github.com/aklivity/zilla/issues/3754) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): concurrent requests share an undecided h2c connection and receive each other responses [\#3795](https://github.com/aklivity/zilla/issues/3795) ([jfallows](https://github.com/jfallows))
- feat\(guard-jwt\): extension point to transform credentials and contribute options [\#3804](https://github.com/aklivity/zilla/issues/3804) ([jfallows](https://github.com/jfallows))
- filesystem-http: trust store and client key store for https [\#3807](https://github.com/aklivity/zilla/issues/3807) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- fix\(binding-filesystem\): honor directory reply flow control [\#3035](https://github.com/aklivity/zilla/pull/3035) ([pcbeingused33](https://github.com/pcbeingused33))
- fix\(binding-kafka\): place cache partitions by a stable hash of topic and partition [\#3565](https://github.com/aklivity/zilla/pull/3565) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt, binding-mqtt-kafka\): keep outbound QoS 1/2 delivery state in the session store [\#3567](https://github.com/aklivity/zilla/pull/3567) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): close the connection when a subscribe stream ends in the middle of a publish [\#3568](https://github.com/aklivity/zilla/pull/3568) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): reserve the full trailers claim before writing a produce flush marker [\#3569](https://github.com/aklivity/zilla/pull/3569) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): keep session state ownership as before when the session state store is disabled [\#3570](https://github.com/aklivity/zilla/pull/3570) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): delete acknowledged produce segments promptly [\#3571](https://github.com/aklivity/zilla/pull/3571) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): mark only a closing produce stream's unacknowledged entries dirty [\#3572](https://github.com/aklivity/zilla/pull/3572) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): never change the position or limit of a shared mapped log buffer [\#3573](https://github.com/aklivity/zilla/pull/3573) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): stage produce logs in a configurable directory with their own segment size [\#3574](https://github.com/aklivity/zilla/pull/3574) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): resume produce at the next unacknowledged offset and cancel with ABORTED [\#3576](https://github.com/aklivity/zilla/pull/3576) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka\): assert the commit order the consumer contract guarantees [\#3577](https://github.com/aklivity/zilla/pull/3577) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): combine CRC32C checksums with precomputed operators [\#3578](https://github.com/aklivity/zilla/pull/3578) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): compute only the outgoing record batch checksum per produce request [\#3579](https://github.com/aklivity/zilla/pull/3579) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): keep the ack mode of record batches buffered behind a produce request [\#3580](https://github.com/aklivity/zilla/pull/3580) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): reject a produce stream when the staging area is full [\#3581](https://github.com/aklivity/zilla/pull/3581) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): pipeline produce requests on a partition connection [\#3582](https://github.com/aklivity/zilla/pull/3582) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): take a cache object reference only while one is held [\#3583](https://github.com/aklivity/zilla/pull/3583) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): default client.produce.max.in.flight to unbounded [\#3585](https://github.com/aklivity/zilla/pull/3585) ([jfallows](https://github.com/jfallows))
- feat\(engine\): close each worker context when the engine worker closes [\#3589](https://github.com/aklivity/zilla/pull/3589) ([jfallows](https://github.com/jfallows))
- fix\(engine\): cancel the timer issued wheel id zero [\#3608](https://github.com/aklivity/zilla/pull/3608) ([jfallows](https://github.com/jfallows))
- feat\(binding-tcp\): add keepalive configuration properties [\#3610](https://github.com/aklivity/zilla/pull/3610) ([jfallows](https://github.com/jfallows))
- fix\(engine\): return the credit of a dropped flush frame [\#3611](https://github.com/aklivity/zilla/pull/3611) ([jfallows](https://github.com/jfallows))
- perf\(engine\): lower the default idle select timeout to 1 ms [\#3614](https://github.com/aklivity/zilla/pull/3614) ([jfallows](https://github.com/jfallows))
- feat\(engine\): wake an idle worker on cross-worker streams writes [\#3616](https://github.com/aklivity/zilla/pull/3616) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add a worker thread lifecycle extension SPI [\#3617](https://github.com/aklivity/zilla/pull/3617) ([jfallows](https://github.com/jfallows))
- fix\(binding-tcp\): close bound listeners when poller registration fails [\#3618](https://github.com/aklivity/zilla/pull/3618) ([jfallows](https://github.com/jfallows))
- feat\(binding-tcp\): add a server listener lifecycle extension SPI [\#3619](https://github.com/aklivity/zilla/pull/3619) ([jfallows](https://github.com/jfallows))
- feat\(engine\): configure worker, task, boss and exporter thread names [\#3620](https://github.com/aklivity/zilla/pull/3620) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): grant the stream window before the application sends in the 100k up front window script [\#3623](https://github.com/aklivity/zilla/pull/3623) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): begin the cache consumer offset commit once the group assignment arrives [\#3624](https://github.com/aklivity/zilla/pull/3624) ([jfallows](https://github.com/jfallows))
- feat\(manager\): install module-declared jvm options into the image [\#3625](https://github.com/aklivity/zilla/pull/3625) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka\): limit the produce requests in flight for the large headers scenario [\#3626](https://github.com/aklivity/zilla/pull/3626) ([jfallows](https://github.com/jfallows))
- feat: make Prefer wait configurable [\#3629](https://github.com/aklivity/zilla/pull/3629) ([akrambek](https://github.com/akrambek))
- fix\(common-agrona\): honor arrayOffset for heap ByteBuffer slices [\#3633](https://github.com/aklivity/zilla/pull/3633) ([jfallows](https://github.com/jfallows))
- fix\(common-agrona\): honor ByteBuffer.arrayOffset\(\) in SafeBuffer heap segment [\#3648](https://github.com/aklivity/zilla/pull/3648) ([jfallows](https://github.com/jfallows))
- fix\(common-agrona\): reject writes on read-only native UnsafeBufferEx views [\#3649](https://github.com/aklivity/zilla/pull/3649) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): read int24 and uint24 fields with correct sign extension [\#3658](https://github.com/aklivity/zilla/pull/3658) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): generate lists with a missing field byte for string and fixed-size members [\#3676](https://github.com/aklivity/zilla/pull/3676) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): read and write variant int24 and uint24 members in the declared byte order [\#3677](https://github.com/aklivity/zilla/pull/3677) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): read unsigned union members in the declared byte order [\#3678](https://github.com/aklivity/zilla/pull/3678) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): write union octets members at their field offset [\#3693](https://github.com/aklivity/zilla/pull/3693) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): pass the byte order to the map16 builder flyweight [\#3694](https://github.com/aklivity/zilla/pull/3694) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): check the varuint32 builder limit before writing [\#3695](https://github.com/aklivity/zilla/pull/3695) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): end retained fetch only after caught up and acknowledged [\#3696](https://github.com/aklivity/zilla/pull/3696) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): check the list default-null mutator against maxLimit [\#3697](https://github.com/aklivity/zilla/pull/3697) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): decode connack receive maximum and session expiry in the client [\#3706](https://github.com/aklivity/zilla/pull/3706) ([jfallows](https://github.com/jfallows))
- fix\(flyweight-maven-plugin\): check the varuint32n builder limit before writing [\#3708](https://github.com/aklivity/zilla/pull/3708) ([jfallows](https://github.com/jfallows))
- fix\(binding-grpc-kafka\): honor flow control credit when re-encoding fetch data [\#3746](https://github.com/aklivity/zilla/pull/3746) ([jfallows](https://github.com/jfallows))
- fix\(binding-grpc-kafka\): copy request metadata for produce headers [\#3748](https://github.com/aklivity/zilla/pull/3748) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): resume a partly consumed string view where the previous step stopped [\#3750](https://github.com/aklivity/zilla/pull/3750) ([jfallows](https://github.com/jfallows))
- feat\(engine\): acquire contiguous runs of slots in BufferPool [\#3752](https://github.com/aklivity/zilla/pull/3752) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): release the decode slot when a rejected request ends [\#3755](https://github.com/aklivity/zilla/pull/3755) ([jfallows](https://github.com/jfallows))
- feat\(engine\): scale the default buffer pool by buffer.pool.slot.ratio [\#3756](https://github.com/aklivity/zilla/pull/3756) ([jfallows](https://github.com/jfallows))
- feat\(engine\): serve spans above the maximum from direct overflow buffers [\#3757](https://github.com/aklivity/zilla/pull/3757) ([jfallows](https://github.com/jfallows))
- perf\(common-agrona\): write ASCII numbers into the buffer without building a String [\#3758](https://github.com/aklivity/zilla/pull/3758) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): stop flaky cache produce ITs from racing segment cleanup [\#3759](https://github.com/aklivity/zilla/pull/3759) ([jfallows](https://github.com/jfallows))
- feat\(engine\): scope the affinity resolved for a logical key [\#3760](https://github.com/aklivity/zilla/pull/3760) ([jfallows](https://github.com/jfallows))
- test\(engine\): apply test binding authorization and vault options per binding [\#3761](https://github.com/aklivity/zilla/pull/3761) ([jfallows](https://github.com/jfallows))
- test\(engine\): assert a compact JWE credentials value in the test binding through the vault [\#3762](https://github.com/aklivity/zilla/pull/3762) ([jfallows](https://github.com/jfallows))
- test\(engine\): make the test exporter report event failures instead of hanging or crashing [\#3763](https://github.com/aklivity/zilla/pull/3763) ([jfallows](https://github.com/jfallows))
- docs\(runtime\): state the acknowledge plus maximum credit invariant for held units [\#3764](https://github.com/aklivity/zilla/pull/3764) ([jfallows](https://github.com/jfallows))
- feat\(engine\): enumerate the workers within an affinity scope and notify when they change [\#3765](https://github.com/aklivity/zilla/pull/3765) ([jfallows](https://github.com/jfallows))
- feat\(common-lang\): add SSLEngineEx and use it in binding-tls [\#3776](https://github.com/aklivity/zilla/pull/3776) ([jfallows](https://github.com/jfallows))
- feat\(engine\): complete guard preauthorize asynchronously [\#3780](https://github.com/aklivity/zilla/pull/3780) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): reply -32602 for unrouted tools/call instead of hanging [\#3781](https://github.com/aklivity/zilla/pull/3781) ([akrambek](https://github.com/akrambek))
- fix\(binding-mcp-kafka\): list only tools matched by a route [\#3782](https://github.com/aklivity/zilla/pull/3782) ([akrambek](https://github.com/akrambek))
- fix\(binding-mcp-http\): reject a resources/read response that violates the output schema [\#3785](https://github.com/aklivity/zilla/pull/3785) ([jfallows](https://github.com/jfallows))
- fix\(engine\): report buffer pool overflow usage as a change [\#3788](https://github.com/aklivity/zilla/pull/3788) ([jfallows](https://github.com/jfallows))
- fix\(examples\): make the mqtt kafka proxy subscribe checks deterministic [\#3789](https://github.com/aklivity/zilla/pull/3789) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): count the v5 property length as a variable byte integer in remaining length [\#3792](https://github.com/aklivity/zilla/pull/3792) ([bassman2112](https://github.com/bassman2112))
- test\(binding-mcp-http\): observe the reply abort when the upstream status is not ok [\#3793](https://github.com/aklivity/zilla/pull/3793) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): offer an undecided h2c connection to one exchange at a time [\#3796](https://github.com/aklivity/zilla/pull/3796) ([jfallows](https://github.com/jfallows))
- feat\(flyweight-maven-plugin\): report the encoded size of variable-length integer values [\#3798](https://github.com/aklivity/zilla/pull/3798) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mqtt\): size variable byte integers with the generated type [\#3799](https://github.com/aklivity/zilla/pull/3799) ([jfallows](https://github.com/jfallows))
- refactor\(binding-kafka\): size compact lengths with the generated type [\#3800](https://github.com/aklivity/zilla/pull/3800) ([jfallows](https://github.com/jfallows))
- feat\(binding-tls\): configure the TLS provider from engine properties [\#3802](https://github.com/aklivity/zilla/pull/3802) ([jfallows](https://github.com/jfallows))
- fix\(engine\): report an exporter close failure once through the engine error handler [\#3803](https://github.com/aklivity/zilla/pull/3803) ([jfallows](https://github.com/jfallows))
- feat\(guard-jwt\): add an extension point for credentials and options [\#3805](https://github.com/aklivity/zilla/pull/3805) ([jfallows](https://github.com/jfallows))
- fix\(filesystem-http\): fail with IOException when no content could be read [\#3808](https://github.com/aklivity/zilla/pull/3808) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): reject a malformed Mcp-Session-Id instead of stopping the engine [\#3809](https://github.com/aklivity/zilla/pull/3809) ([akrambek](https://github.com/akrambek))
- feat\(filesystem-http\): trust store and key store settings for https [\#3810](https://github.com/aklivity/zilla/pull/3810) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): offer an undecided h2c connection to one exchange at a time [\#3811](https://github.com/aklivity/zilla/pull/3811) ([jfallows](https://github.com/jfallows))

## [2.8.1](https://github.com/aklivity/zilla/tree/2.8.1) (2026-11-25)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.7.1...2.8.1)

**Fixed bugs:**

- mqtt-kafka: engine crashes \(IndexOutOfBoundsException in SyncGroup encode\) after ~400 concurrent QoS 1 subscribers [\#3288](https://github.com/aklivity/zilla/issues/3288) ([ankitk-me](https://github.com/ankitk-me))
- mqtt-kafka: QoS 1 PUBACK \(reason 0\) returned for messages that are not in Kafka after high-rate ingest [\#3289](https://github.com/aklivity/zilla/issues/3289) ([ankitk-me](https://github.com/ankitk-me))
- mqtt-kafka: some QoS 1 subscribers get SUBACK but never receive messages when they subscribe before publishing starts; some first get DISCONNECT 131 [\#3290](https://github.com/aklivity/zilla/issues/3290) ([ankitk-me](https://github.com/ankitk-me))
- binding-kafka: produce client sends each record without a producer id in its own batch and request [\#3299](https://github.com/aklivity/zilla/issues/3299) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: a QoS 2 PUBLISH crashes the engine \(NoSuchElementException in KafkaOffsetCommitStream.onKafkaWindow\) [\#3303](https://github.com/aklivity/zilla/issues/3303) ([ankitk-me](https://github.com/ankitk-me))
- engine: Zilla fails to start with 32 workers \(the default on a 32-vCPU host\): "affinity mask must specify at least one bit" [\#3304](https://github.com/aklivity/zilla/issues/3304) ([ankitk-me](https://github.com/ankitk-me))
- mqtt-kafka: Zilla stops sending CONNACK to every client once pending clients start giving up [\#3306](https://github.com/aklivity/zilla/issues/3306) ([ankitk-me](https://github.com/ankitk-me))
- mqtt: the server ignores the client's Receive Maximum and sends more unacknowledged QoS 1 and 2 PUBLISH packets than it allows [\#3352](https://github.com/aklivity/zilla/issues/3352) ([ankitk-me](https://github.com/ankitk-me))
- kafka: engine stops with IndexOutOfBoundsException in KafkaClientConnectionPool while reading a Kafka response header [\#3424](https://github.com/aklivity/zilla/issues/3424) ([ankitk-me](https://github.com/ankitk-me))
- mqtt-kafka: a few clients never get CONNACK \(2.8.0-rc5\) [\#3517](https://github.com/aklivity/zilla/issues/3517) ([ankitk-me](https://github.com/ankitk-me))
- kafka cache: JVM crashes with SIGSEGV in `KafkaCachePartition.Node.clean` during produce-side segment compaction \(2.8.0-rc6\) [\#3536](https://github.com/aklivity/zilla/issues/3536) ([ankitk-me](https://github.com/ankitk-me))

**Closed issues:**

- binding-mcp-grpc: auto-generate MCP tools from gRPC service definitions [\#2280](https://github.com/aklivity/zilla/issues/2280) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: concurrent first connects after a fresh Kafka are disconnected with 0x8E \(session taken over\) [\#3101](https://github.com/aklivity/zilla/issues/3101) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: PUBACKs for pipelined QoS 1 PUBLISH packets are returned out of order [\#3102](https://github.com/aklivity/zilla/issues/3102) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: reusing a client id right after disconnect can briefly fail to connect [\#3103](https://github.com/aklivity/zilla/issues/3103) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: delete the consumer group offsets of a session when it expires [\#3204](https://github.com/aklivity/zilla/issues/3204) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: reset the group offsets on Clean Start when publish.qos.max is below 2 [\#3205](https://github.com/aklivity/zilla/issues/3205) ([jfallows](https://github.com/jfallows))
- mqtt: decide the reaction to a failed PUBLISH in one place instead of separate unroutable and failure paths [\#3229](https://github.com/aklivity/zilla/issues/3229) ([jfallows](https://github.com/jfallows))
- mqtt: v5 UNSUBSCRIBE properties are never read or validated [\#3250](https://github.com/aklivity/zilla/issues/3250) ([jfallows](https://github.com/jfallows))
- mqtt: a v5 SUBSCRIBE whose Topic Filter does not fit in the packet is accepted [\#3251](https://github.com/aklivity/zilla/issues/3251) ([jfallows](https://github.com/jfallows))
- mqtt: the client takes its inbound Topic Alias Maximum from the CONNACK, not from the value it advertised in CONNECT [\#3252](https://github.com/aklivity/zilla/issues/3252) ([jfallows](https://github.com/jfallows))
- binding-kafka: cover a failed meta refresh and several streams sharing one refresh on an unknown broker id [\#3254](https://github.com/aklivity/zilla/issues/3254) ([jfallows](https://github.com/jfallows))
- binding-kafka: a failure of any meta stream on a route releases the streams waiting for a broker table refresh \(design\) [\#3255](https://github.com/aklivity/zilla/issues/3255) ([jfallows](https://github.com/jfallows))
- binding-kafka: reconnectAttempt in KafkaClientApiFactory is never reset [\#3256](https://github.com/aklivity/zilla/issues/3256) ([jfallows](https://github.com/jfallows))
- mqtt: strings in MQTT packets are not checked for well-formed UTF-8 or for U+0000 [\#3257](https://github.com/aklivity/zilla/issues/3257) ([jfallows](https://github.com/jfallows))
- mqtt: validate topic names: wildcard characters in a PUBLISH topic name or Response Topic, and an empty topic name or filter [\#3258](https://github.com/aklivity/zilla/issues/3258) ([jfallows](https://github.com/jfallows))
- mqtt: a wildcard topic filter matches topic names that begin with $ [\#3259](https://github.com/aklivity/zilla/issues/3259) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: a trailing empty topic level is lost when topic names and filters are split [\#3260](https://github.com/aklivity/zilla/issues/3260) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: filter a/\# does not match topic a [\#3261](https://github.com/aklivity/zilla/issues/3261) ([jfallows](https://github.com/jfallows))
- mqtt: the length of an outbound PUBLISH counts the characters of the topic name, not its UTF-8 bytes [\#3262](https://github.com/aklivity/zilla/issues/3262) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: a group offsets request is skipped when the first window is smaller than the request instead of waiting for credit [\#3271](https://github.com/aklivity/zilla/issues/3271) ([jfallows](https://github.com/jfallows))
- mqtt: a reset of a publish stream while an empty-payload PUBLISH waits for its window re-reads the packet instead of rejecting it [\#3278](https://github.com/aklivity/zilla/issues/3278) ([jfallows](https://github.com/jfallows))
- mqtt: an unsupported protocol level is always answered with a v5 CONNACK, never with the v3.1.1 return code 0x01 [\#3319](https://github.com/aklivity/zilla/issues/3319) ([jfallows](https://github.com/jfallows))
- mqtt: CONNACK reason codes that are not valid for the protocol version of the client are sent [\#3320](https://github.com/aklivity/zilla/issues/3320) ([jfallows](https://github.com/jfallows))
- mqtt: a CONNECT with a rejected client id or failed authentication is closed without a CONNACK reason code [\#3321](https://github.com/aklivity/zilla/issues/3321) ([jfallows](https://github.com/jfallows))
- mqtt: a CONNECT with payload bytes that its flags do not announce is not rejected [\#3322](https://github.com/aklivity/zilla/issues/3322) ([jfallows](https://github.com/jfallows))
- mqtt: between CONNECT and CONNACK a second CONNECT is processed, a pipelined PINGREQ is answered first, and a takeover sends DISCONNECT first [\#3323](https://github.com/aklivity/zilla/issues/3323) ([jfallows](https://github.com/jfallows))
- mqtt: a client DISCONNECT with a reason code of 0x80 or above discards the Will Message [\#3324](https://github.com/aklivity/zilla/issues/3324) ([jfallows](https://github.com/jfallows))
- mqtt: a client DISCONNECT with a Reason String or User Property is rejected, and its Session Expiry Interval is checked against the wrong value and never applied [\#3325](https://github.com/aklivity/zilla/issues/3325) ([jfallows](https://github.com/jfallows))
- mqtt: a v5 DISCONNECT with only a reason code is rejected, and the remaining length of a DISCONNECT is not checked [\#3326](https://github.com/aklivity/zilla/issues/3326) ([jfallows](https://github.com/jfallows))
- mqtt: the keep alive limits are applied to MQTT 3.1.1 clients, which cannot be told, so Keep Alive 0 cannot turn keep alive off \(design\) [\#3327](https://github.com/aklivity/zilla/issues/3327) ([jfallows](https://github.com/jfallows))
- mqtt: a PUBLISH with both QoS bits set, packet id 0 or DUP on QoS 0, a PINGREQ with flags or a body, and packet type 0 are not rejected as malformed [\#3328](https://github.com/aklivity/zilla/issues/3328) ([jfallows](https://github.com/jfallows))
- mqtt: a packet whose body does not parse is answered with Protocol Error 0x82 instead of Malformed Packet 0x81, and a Subscription Identifier in a client PUBLISH with 0x81 instead of 0x82 [\#3329](https://github.com/aklivity/zilla/issues/3329) ([jfallows](https://github.com/jfallows))
- mqtt: a MQTT 3.1.1 packet larger than the decode window is never decoded and the connection stalls until keep-alive expires [\#3330](https://github.com/aklivity/zilla/issues/3330) ([jfallows](https://github.com/jfallows))
- mqtt: a server DISCONNECT carries only one of Reason String and Server Reference, and no User Properties [\#3331](https://github.com/aklivity/zilla/issues/3331) ([jfallows](https://github.com/jfallows))
- mqtt: a CONNECT whose Will Topic or Will Response Topic contains wildcard characters is accepted [\#3334](https://github.com/aklivity/zilla/issues/3334) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: a second session expiry signal for the same client leaves the first expiry timer running [\#3369](https://github.com/aklivity/zilla/issues/3369) ([jfallows](https://github.com/jfallows))
- mqtt: session expiry and will delay signals carry a 32-bit millisecond delay, capping them at about 24.8 days [\#3370](https://github.com/aklivity/zilla/issues/3370) ([jfallows](https://github.com/jfallows))
- mqtt: Session Present is 0 for a non-clean session whose state is only messages in flight [\#3371](https://github.com/aklivity/zilla/issues/3371) ([jfallows](https://github.com/jfallows))
- mqtt: the session.expiry.grace.period property is read but never used [\#3372](https://github.com/aklivity/zilla/issues/3372) ([jfallows](https://github.com/jfallows))
- MQTT will delay interval above 2147483647 seconds is read as negative and the stored will record clamps it [\#3384](https://github.com/aklivity/zilla/issues/3384) ([jfallows](https://github.com/jfallows))
- flyweight: union uint32 member accessor sign-extends values of 2^31 and above [\#3387](https://github.com/aklivity/zilla/issues/3387) ([jfallows](https://github.com/jfallows))
- mqtt: Response Topic is replaced by the Kafka topic name, and Correlation Data and User Properties carry over to later PUBLISH packets [\#3397](https://github.com/aklivity/zilla/issues/3397) ([jfallows](https://github.com/jfallows))
- mqtt: CONNACK and DISCONNECT Reason String and User Properties are not checked against the client's Maximum Packet Size [\#3398](https://github.com/aklivity/zilla/issues/3398) ([jfallows](https://github.com/jfallows))
- store-memory: StoreContext.detach does not remove the detaching worker's watchers [\#3529](https://github.com/aklivity/zilla/issues/3529) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-mcp-grpc\): add mcp-grpc client binding that exposes gRPC methods as MCP tools [\#2734](https://github.com/aklivity/zilla/pull/2734) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): retry init producer id on retriable errors [\#3104](https://github.com/aklivity/zilla/pull/3104) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): send PUBACK and PUBREC in publish receive order [\#3106](https://github.com/aklivity/zilla/pull/3106) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): share group stream for Kafka share groups [\#3109](https://github.com/aklivity/zilla/pull/3109) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): MQTT 5 shared subscriptions in server and client [\#3110](https://github.com/aklivity/zilla/pull/3110) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): shared subscriptions for QoS 0 and 1 over Kafka share groups [\#3111](https://github.com/aklivity/zilla/pull/3111) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): acknowledge subscribe after application streams begin [\#3112](https://github.com/aklivity/zilla/pull/3112) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): complete in-flight deliveries when unsubscribing [\#3113](https://github.com/aklivity/zilla/pull/3113) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): QoS 2 claim tickets for shared subscriptions [\#3114](https://github.com/aklivity/zilla/pull/3114) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): epoch registry for the lifecycle of a shared subscription [\#3115](https://github.com/aklivity/zilla/pull/3115) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): act on session offsets fetch only once [\#3119](https://github.com/aklivity/zilla/pull/3119) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): share stream fixes found against a real broker and mqtt.kafka.proxy example [\#3154](https://github.com/aklivity/zilla/pull/3154) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): cover identical re-subscribe receiving a suback [\#3155](https://github.com/aklivity/zilla/pull/3155) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): bound the QoS 2 recovery fetch at the log end [\#3156](https://github.com/aklivity/zilla/pull/3156) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): complete in-flight shared deliveries before the unsubscribe state write [\#3157](https://github.com/aklivity/zilla/pull/3157) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer a v5 UNSUBSCRIBE property that is not valid as Malformed Packet [\#3263](https://github.com/aklivity/zilla/pull/3263) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): validate client inbound Topic Alias against advertised maximum [\#3264](https://github.com/aklivity/zilla/pull/3264) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer a v5 SUBSCRIBE whose Topic Filter does not fit in the packet as Malformed Packet [\#3266](https://github.com/aklivity/zilla/pull/3266) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): delete the group offsets of a session when it expires [\#3267](https://github.com/aklivity/zilla/pull/3267) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): restart api client reconnect back-off after a connection opens [\#3268](https://github.com/aklivity/zilla/pull/3268) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka\): cover a failed meta refresh and a shared refresh on an unknown broker id [\#3270](https://github.com/aklivity/zilla/pull/3270) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): write a group offsets request as the kafka credit allows [\#3272](https://github.com/aklivity/zilla/pull/3272) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): reset the group offsets on Clean Start when publish.qos.max is below 2 [\#3273](https://github.com/aklivity/zilla/pull/3273) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): keep a trailing empty topic level when splitting topic names and filters [\#3274](https://github.com/aklivity/zilla/pull/3274) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): release waiting streams on the first refresh or when the last meta stream is gone [\#3276](https://github.com/aklivity/zilla/pull/3276) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mqtt\): decide the reaction to a failed PUBLISH in one place [\#3277](https://github.com/aklivity/zilla/pull/3277) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): count the UTF-8 bytes of the topic name in an outbound PUBLISH [\#3279](https://github.com/aklivity/zilla/pull/3279) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): match the parent level of a filter ending in the multi-level wildcard [\#3280](https://github.com/aklivity/zilla/pull/3280) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject topic names and filters that violate the topic rules [\#3281](https://github.com/aklivity/zilla/pull/3281) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject CONNECT strings that are ill-formed UTF-8 or contain U+0000 [\#3282](https://github.com/aklivity/zilla/pull/3282) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject PUBLISH, SUBSCRIBE and UNSUBSCRIBE strings that are ill-formed UTF-8 or contain U+0000 [\#3283](https://github.com/aklivity/zilla/pull/3283) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject CONNACK and PUBLISH strings from the Server that are ill-formed UTF-8 or contain U+0000 [\#3284](https://github.com/aklivity/zilla/pull/3284) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): wrap group assignment userdata at buffer start [\#3292](https://github.com/aklivity/zilla/pull/3292) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): validate events pulled through the JsonParserEx API [\#3293](https://github.com/aklivity/zilla/pull/3293) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): rejoin group when topic metadata is updated after joining [\#3294](https://github.com/aklivity/zilla/pull/3294) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): acknowledge qos1 publish only as far as kafka has acknowledged it [\#3295](https://github.com/aklivity/zilla/pull/3295) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): batch records that have no producer id [\#3300](https://github.com/aklivity/zilla/pull/3300) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject an empty-payload PUBLISH whose stream is reset before its window opens [\#3302](https://github.com/aklivity/zilla/pull/3302) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): complete a qos2 offset commit when kafka acknowledges it [\#3309](https://github.com/aklivity/zilla/pull/3309) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): send client publish at QoS 1 and handle PUBACK [\#3311](https://github.com/aklivity/zilla/pull/3311) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): complete client publish at QoS 2 with PUBREC, PUBREL and PUBCOMP [\#3312](https://github.com/aklivity/zilla/pull/3312) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): abort an api request that ends before its body is sent [\#3316](https://github.com/aklivity/zilla/pull/3316) ([jfallows](https://github.com/jfallows))
- fix\(engine\): use long affinity masks and limit workers to 64 [\#3317](https://github.com/aklivity/zilla/pull/3317) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject connect payload bytes that the connect flags do not announce [\#3332](https://github.com/aklivity/zilla/pull/3332) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer unsupported protocol level 4 with v3.1.1 connack return code 1 [\#3333](https://github.com/aklivity/zilla/pull/3333) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): do not match topic names beginning with $ to wildcard-first filters [\#3335](https://github.com/aklivity/zilla/pull/3335) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): map every connack reason code to a code valid for the protocol version [\#3336](https://github.com/aklivity/zilla/pull/3336) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer a rejected v3.1.1 client id with connack return code 2 [\#3337](https://github.com/aklivity/zilla/pull/3337) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject second connect and defer pingreq before connack, takeover closes without disconnect [\#3340](https://github.com/aklivity/zilla/pull/3340) ([jfallows](https://github.com/jfallows))
- perf\(common-json\): resolve $ref chains once and describe verbatim runs by structure [\#3341](https://github.com/aklivity/zilla/pull/3341) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): publish the will for a client disconnect with an error reason code [\#3342](https://github.com/aklivity/zilla/pull/3342) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): accept reason string and user property on client disconnect [\#3343](https://github.com/aklivity/zilla/pull/3343) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): decode client disconnect by its remaining length [\#3344](https://github.com/aklivity/zilla/pull/3344) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): decode v3.1.1 packets larger than the decode window in fragments [\#3345](https://github.com/aklivity/zilla/pull/3345) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject malformed publish flags, pingreq and packet type zero [\#3346](https://github.com/aklivity/zilla/pull/3346) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): complete a session offset commit when kafka acknowledges it [\#3347](https://github.com/aklivity/zilla/pull/3347) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer a packet body that does not parse with malformed packet [\#3348](https://github.com/aklivity/zilla/pull/3348) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): send both reason string and server reference in a server disconnect [\#3349](https://github.com/aklivity/zilla/pull/3349) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject wildcards in the will topic and will response topic [\#3350](https://github.com/aklivity/zilla/pull/3350) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): carry DISCONNECT session expiry on session END [\#3353](https://github.com/aklivity/zilla/pull/3353) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): add maximum.packet.size property [\#3354](https://github.com/aklivity/zilla/pull/3354) ([jfallows](https://github.com/jfallows))
- feat\(binding-tcp\): listen on every worker and balance accepted connections [\#3355](https://github.com/aklivity/zilla/pull/3355) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): send user properties and drain buffered DISCONNECT [\#3356](https://github.com/aklivity/zilla/pull/3356) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): bound outstanding QoS 1 and 2 PUBLISH by client Receive Maximum [\#3357](https://github.com/aklivity/zilla/pull/3357) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): commit subscribe offsets by delivered record, not by count [\#3358](https://github.com/aklivity/zilla/pull/3358) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): remove three v5 publish scripts that require rejecting valid packets [\#3359](https://github.com/aklivity/zilla/pull/3359) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer a failed CONNECT authentication or authorization with CONNACK [\#3360](https://github.com/aklivity/zilla/pull/3360) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): coalesce pending consumer offset commits for a partition [\#3361](https://github.com/aklivity/zilla/pull/3361) ([jfallows](https://github.com/jfallows))
- fix\(binding-tls\): regenerate test certificates that expired on 2026-11-18 [\#3362](https://github.com/aklivity/zilla/pull/3362) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): raise the default keep.alive.minimum to 60 seconds [\#3364](https://github.com/aklivity/zilla/pull/3364) ([jfallows](https://github.com/jfallows))
- fix\(engine,exporter-otlp,exporter-prometheus\): export millisecond histograms with exact bucket bounds [\#3365](https://github.com/aklivity/zilla/pull/3365) ([akrambek](https://github.com/akrambek))
- fix\(metrics-http\): record http.duration for requests rejected by the next binding [\#3366](https://github.com/aklivity/zilla/pull/3366) ([akrambek](https://github.com/akrambek))
- fix\(binding-asyncapi,binding-mqtt\): carry stream affinity through composites and copy client publish payload by size [\#3368](https://github.com/aklivity/zilla/pull/3368) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): cancel the earlier expiry timer when a later expiry signal replaces it [\#3373](https://github.com/aklivity/zilla/pull/3373) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): store an empty session state when a connect finds none [\#3374](https://github.com/aklivity/zilla/pull/3374) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): remove the unused session.expiry.grace.period property [\#3375](https://github.com/aklivity/zilla/pull/3375) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): add a CONNECT/CONNACK handshake benchmark [\#3376](https://github.com/aklivity/zilla/pull/3376) ([jfallows](https://github.com/jfallows))
- test\(engine\): size EngineBenchTest engine with worker.capacity 64 [\#3377](https://github.com/aklivity/zilla/pull/3377) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): deliver the session ownership acquire signal immediately [\#3379](https://github.com/aklivity/zilla/pull/3379) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): save and restore the state of a validating parser [\#3380](https://github.com/aklivity/zilla/pull/3380) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): carry session expiry and will delays beyond 24.8 days [\#3381](https://github.com/aklivity/zilla/pull/3381) ([jfallows](https://github.com/jfallows))
- feat\(engine\): read a metric per worker from the engine extension context [\#3382](https://github.com/aklivity/zilla/pull/3382) ([jfallows](https://github.com/jfallows))
- feat\(engine\): count listening channels registered and cancelled per worker [\#3383](https://github.com/aklivity/zilla/pull/3383) ([jfallows](https://github.com/jfallows))
- perf\(engine\): use a finer timer wheel resolution [\#3385](https://github.com/aklivity/zilla/pull/3385) ([jfallows](https://github.com/jfallows))
- fix\(flyweight\): mask unsigned 32-bit union members as long [\#3389](https://github.com/aklivity/zilla/pull/3389) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): keep the client id in its wire form and build the ownership record once [\#3390](https://github.com/aklivity/zilla/pull/3390) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): carry the will delay interval as unsigned 32-bit seconds [\#3391](https://github.com/aklivity/zilla/pull/3391) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): restart the verbatim run after trimming a dropped first member's separator [\#3392](https://github.com/aklivity/zilla/pull/3392) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): persist publish properties as bytes, and stop carrying them over between messages [\#3393](https://github.com/aklivity/zilla/pull/3393) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): deliver the publisher's Response Topic to subscribers [\#3402](https://github.com/aklivity/zilla/pull/3402) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): omit reason details that exceed the client's maximum packet size [\#3403](https://github.com/aklivity/zilla/pull/3403) ([jfallows](https://github.com/jfallows))
- perf\(common-json\): evaluate schema validation on a stack of frames [\#3407](https://github.com/aklivity/zilla/pull/3407) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): disable the will stream in the session tests that do not exercise it [\#3409](https://github.com/aklivity/zilla/pull/3409) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): add a session handshake benchmark [\#3410](https://github.com/aklivity/zilla/pull/3410) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): build the session expiry signal key without allocating [\#3411](https://github.com/aklivity/zilla/pull/3411) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): build the group id by concatenation instead of String.format [\#3412](https://github.com/aklivity/zilla/pull/3412) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): cover inbound QoS 2 publisher abort and recovery [\#3413](https://github.com/aklivity/zilla/pull/3413) ([jfallows](https://github.com/jfallows))
- fix\(engine\): make event accessor creation thread-safe [\#3416](https://github.com/aklivity/zilla/pull/3416) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): avoid per-connection collections for acknowledge and pending request state [\#3421](https://github.com/aklivity/zilla/pull/3421) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark publishing on connected sessions [\#3422](https://github.com/aklivity/zilla/pull/3422) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): validate UTF-8 and decode publish properties without allocating [\#3423](https://github.com/aklivity/zilla/pull/3423) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): disconnect sessions when guard session expires [\#3426](https://github.com/aklivity/zilla/pull/3426) ([akrambek](https://github.com/akrambek))
- perf\(binding-mqtt\): decode publish topic and properties without allocating [\#3427](https://github.com/aklivity/zilla/pull/3427) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark subscribing and unsubscribing on connected sessions [\#3428](https://github.com/aklivity/zilla/pull/3428) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): open session handshake streams in parallel [\#3429](https://github.com/aklivity/zilla/pull/3429) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): subscribe and unsubscribe without stream pipelines [\#3430](https://github.com/aklivity/zilla/pull/3430) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark delivering messages to subscribed sessions [\#3431](https://github.com/aklivity/zilla/pull/3431) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka\): add benchmark of the client connection pool against a delayed broker stub [\#3432](https://github.com/aklivity/zilla/pull/3432) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): deliver messages to subscribers without allocating [\#3433](https://github.com/aklivity/zilla/pull/3433) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): frame pooled connection responses across DATA frames [\#3434](https://github.com/aklivity/zilla/pull/3434) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): allocate cache client fetch stream value buffer only for value models [\#3435](https://github.com/aklivity/zilla/pull/3435) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark delivering one topic to many subscribers [\#3436](https://github.com/aklivity/zilla/pull/3436) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): resolve the deliverable subscription without parsing share names [\#3437](https://github.com/aklivity/zilla/pull/3437) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark delivering to a shared subscription group [\#3438](https://github.com/aklivity/zilla/pull/3438) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): subscribe and unsubscribe with fewer allocations [\#3439](https://github.com/aklivity/zilla/pull/3439) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): acknowledge responses discarded after a pooled stream is aborted [\#3440](https://github.com/aklivity/zilla/pull/3440) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): build consistent produce record batches under a short network window [\#3441](https://github.com/aklivity/zilla/pull/3441) ([jfallows](https://github.com/jfallows))
- fix\(common-protobuf,model-protobuf\): resolve well-known types, reject on schema compile failure [\#3442](https://github.com/aklivity/zilla/pull/3442) ([akrambek](https://github.com/akrambek))
- test\(binding-mqtt-kafka\): benchmark publishing on open publish streams [\#3443](https://github.com/aklivity/zilla/pull/3443) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark delivering messages to subscribers [\#3444](https://github.com/aklivity/zilla/pull/3444) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark delivering one message to many subscribers [\#3445](https://github.com/aklivity/zilla/pull/3445) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark shared subscription delivery [\#3446](https://github.com/aklivity/zilla/pull/3446) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): bound pooled response slice by bytes left in frame [\#3448](https://github.com/aklivity/zilla/pull/3448) ([akrambek](https://github.com/akrambek))
- fix\(filesystem-http\): failed request keeps last known content [\#3449](https://github.com/aklivity/zilla/pull/3449) ([akrambek](https://github.com/akrambek))
- perf\(binding-mqtt-kafka\): acknowledge delivered messages without per-ack garbage [\#3450](https://github.com/aklivity/zilla/pull/3450) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): write the subscribe data extension through a prebound writer [\#3451](https://github.com/aklivity/zilla/pull/3451) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): parse shared subscription filters once [\#3452](https://github.com/aklivity/zilla/pull/3452) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): tombstone expiry signal once session expires [\#3453](https://github.com/aklivity/zilla/pull/3453) ([akrambek](https://github.com/akrambek))
- perf\(binding-mqtt-kafka\): read the payload format without allocating [\#3454](https://github.com/aklivity/zilla/pull/3454) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): cancel connection timers when the connection closes [\#3455](https://github.com/aklivity/zilla/pull/3455) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): authenticate api requests with SCRAM [\#3456](https://github.com/aklivity/zilla/pull/3456) ([akrambek](https://github.com/akrambek))
- perf\(binding-mqtt\): create per-connection collections on first use [\#3457](https://github.com/aklivity/zilla/pull/3457) ([jfallows](https://github.com/jfallows))
- feat\(common-agrona\): add immutable empty collection instances [\#3458](https://github.com/aklivity/zilla/pull/3458) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): wrap the encoded client id once per connection [\#3459](https://github.com/aklivity/zilla/pull/3459) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): create session stream collections on first use [\#3460](https://github.com/aklivity/zilla/pull/3460) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): frame pooled connection requests across DATA frames [\#3461](https://github.com/aklivity/zilla/pull/3461) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark publishing at QoS 2 on connected sessions [\#3462](https://github.com/aklivity/zilla/pull/3462) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt\): build the session flush extension without a lambda [\#3463](https://github.com/aklivity/zilla/pull/3463) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark delivering at QoS 2 to subscribed sessions [\#3464](https://github.com/aklivity/zilla/pull/3464) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark with a configurable number of connected sessions [\#3465](https://github.com/aklivity/zilla/pull/3465) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark publishing retained messages [\#3466](https://github.com/aklivity/zilla/pull/3466) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): benchmark replaying retained messages to subscribed sessions [\#3467](https://github.com/aklivity/zilla/pull/3467) ([jfallows](https://github.com/jfallows))
- perf\(engine\): bound the timer wheel's memory when many timers share a tick [\#3468](https://github.com/aklivity/zilla/pull/3468) ([jfallows](https://github.com/jfallows))
- refactor\(engine\): read time from the engine clock across components [\#3469](https://github.com/aklivity/zilla/pull/3469) ([jfallows](https://github.com/jfallows))
- test\(guard-jwt\): cover the guard through the engine [\#3470](https://github.com/aklivity/zilla/pull/3470) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): compute the expiry of shared messages in seconds [\#3472](https://github.com/aklivity/zilla/pull/3472) ([jfallows](https://github.com/jfallows))
- test\(exporter-otlp\): drive the event exporter from a test clock [\#3473](https://github.com/aklivity/zilla/pull/3473) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark QoS 2 publish [\#3475](https://github.com/aklivity/zilla/pull/3475) ([jfallows](https://github.com/jfallows))
- test: advance the engine clock instead of sleeping in clock-driven ITs [\#3476](https://github.com/aklivity/zilla/pull/3476) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark QoS 2 delivery and fanout [\#3477](https://github.com/aklivity/zilla/pull/3477) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark with many established sessions [\#3478](https://github.com/aklivity/zilla/pull/3478) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): log invalid client responses without a request type instead of crashing the worker [\#3479](https://github.com/aklivity/zilla/pull/3479) ([akrambek](https://github.com/akrambek))
- feat\(binding-kafka\): serve cache server partitions from the worker chosen by topic partition [\#3480](https://github.com/aklivity/zilla/pull/3480) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark retained messages [\#3481](https://github.com/aklivity/zilla/pull/3481) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark persistent sessions and late acknowledgements [\#3482](https://github.com/aklivity/zilla/pull/3482) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): refresh kafka client metadata single-flight through the client store [\#3483](https://github.com/aklivity/zilla/pull/3483) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): acknowledge session signals so the signal stream keeps its credit [\#3484](https://github.com/aklivity/zilla/pull/3484) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt-kafka\): benchmark will messages [\#3485](https://github.com/aklivity/zilla/pull/3485) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): remove per-message route resolution allocation on subscribe and resume [\#3486](https://github.com/aklivity/zilla/pull/3486) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): avoid repeated string work when opening subscriptions [\#3487](https://github.com/aklivity/zilla/pull/3487) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): hoist share acknowledge writers [\#3488](https://github.com/aklivity/zilla/pull/3488) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): remove per-message allocation on publish and QoS 2 publish [\#3489](https://github.com/aklivity/zilla/pull/3489) ([jfallows](https://github.com/jfallows))
- test\(engine\): queue an inline connect behind pending k3po tasks [\#3493](https://github.com/aklivity/zilla/pull/3493) ([jfallows](https://github.com/jfallows))
- fix\(common-agrona\): retry a wrap claim when the tail snapshot is stale [\#3494](https://github.com/aklivity/zilla/pull/3494) ([jfallows](https://github.com/jfallows))
- test\(examples\): include the kafka client store option in the inspect.schema expected output [\#3495](https://github.com/aklivity/zilla/pull/3495) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): cut per-subscription allocation when opening a subscription [\#3497](https://github.com/aklivity/zilla/pull/3497) ([jfallows](https://github.com/jfallows))
- perf\(flyweight\): reuse primitive array iterators across wrap [\#3498](https://github.com/aklivity/zilla/pull/3498) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): hoist session state subscription writers on resume [\#3499](https://github.com/aklivity/zilla/pull/3499) ([jfallows](https://github.com/jfallows))
- feat\(engine\): count connections rebalanced to another worker per worker [\#3500](https://github.com/aklivity/zilla/pull/3500) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): serve cache server partitions pinned to a worker without a meta stream [\#3501](https://github.com/aklivity/zilla/pull/3501) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): copy will signal client id for will fetch stream [\#3502](https://github.com/aklivity/zilla/pull/3502) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): track in-flight packet ids without an object per message [\#3503](https://github.com/aklivity/zilla/pull/3503) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): match session subscription filters without allocating a String [\#3504](https://github.com/aklivity/zilla/pull/3504) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): read shared subscription extensions without a lambda per message [\#3505](https://github.com/aklivity/zilla/pull/3505) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): track pending publish partitions without allocating per message [\#3506](https://github.com/aklivity/zilla/pull/3506) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): write the message expiry header without allocating per message [\#3507](https://github.com/aklivity/zilla/pull/3507) ([jfallows](https://github.com/jfallows))
- perf\(binding-mqtt-kafka\): encode the constant publish headers once per stream [\#3508](https://github.com/aklivity/zilla/pull/3508) ([jfallows](https://github.com/jfallows))
- test\(flyweight-maven-plugin\): benchmark building arrays of structs and of variant strings [\#3509](https://github.com/aklivity/zilla/pull/3509) ([jfallows](https://github.com/jfallows))
- perf\(flyweight-maven-plugin\): skip the array item rebuild pass for item types that do not rebuild [\#3510](https://github.com/aklivity/zilla/pull/3510) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): retain interned topic names in the cache and client route [\#3512](https://github.com/aklivity/zilla/pull/3512) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): faster fetch fanout, fewer flushes and syscalls, native scratch buffers [\#3513](https://github.com/aklivity/zilla/pull/3513) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): defer cache consumer offset commit until group joined [\#3515](https://github.com/aklivity/zilla/pull/3515) ([akrambek](https://github.com/akrambek))
- test\(binding-kafka\): benchmark the cache server produce and populate path [\#3520](https://github.com/aklivity/zilla/pull/3520) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): release session signal decode slot after every signal [\#3521](https://github.com/aklivity/zilla/pull/3521) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): remove per-record allocation in the cache server produce and populate path [\#3522](https://github.com/aklivity/zilla/pull/3522) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): hash session state by client id and cover multi-partition sessions topic [\#3523](https://github.com/aklivity/zilla/pull/3523) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): complete session handshakes that never received a CONNACK [\#3524](https://github.com/aklivity/zilla/pull/3524) ([jfallows](https://github.com/jfallows))
- feat\(examples\): create mqtt-sessions topic with 4 partitions [\#3525](https://github.com/aklivity/zilla/pull/3525) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): keep pooled responses in step with requests and the fetch latest offset at or past stable [\#3526](https://github.com/aklivity/zilla/pull/3526) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): roll cache segment before an entry that would not fit [\#3527](https://github.com/aklivity/zilla/pull/3527) ([jfallows](https://github.com/jfallows))
- test\(store-memory\): benchmark the store operations for per-client state [\#3528](https://github.com/aklivity/zilla/pull/3528) ([jfallows](https://github.com/jfallows))
- fix\(store-memory\): remove a detached worker's watchers [\#3531](https://github.com/aklivity/zilla/pull/3531) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): ignore the remaining fragments of a merged produce message rejected on its first fragment [\#3532](https://github.com/aklivity/zilla/pull/3532) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add mandatory expire to StoreHandler [\#3533](https://github.com/aklivity/zilla/pull/3533) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mqtt\): move shared subscription state from mqtt-kafka to the mqtt binding's store [\#3534](https://github.com/aklivity/zilla/pull/3534) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): index active segment hash entries by key for ancestor lookup [\#3537](https://github.com/aklivity/zilla/pull/3537) ([jfallows](https://github.com/jfallows))
- test\(engine\): gate store.expire and store.watch scripts on the delivered notification [\#3538](https://github.com/aklivity/zilla/pull/3538) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): elide kafka session work for clean sessions without a will [\#3539](https://github.com/aklivity/zilla/pull/3539) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): fold produce entry claim block into trailing padding [\#3540](https://github.com/aklivity/zilla/pull/3540) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): one kafka record per inbound qos 2 publish on a session store; session owner takeover ordering [\#3541](https://github.com/aklivity/zilla/pull/3541) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add touch to StoreHandler [\#3542](https://github.com/aklivity/zilla/pull/3542) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): produce qos 2 messages in flight with distinct producer sequences [\#3544](https://github.com/aklivity/zilla/pull/3544) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add expiration to StoreHandler writes [\#3545](https://github.com/aklivity/zilla/pull/3545) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): release shared memberships when a client state expires [\#3547](https://github.com/aklivity/zilla/pull/3547) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): keep session subscription state in the store [\#3548](https://github.com/aklivity/zilla/pull/3548) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): keep outbound QoS 1/2 delivery state off Kafka on a stored session [\#3549](https://github.com/aklivity/zilla/pull/3549) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): carry persistent inbound state in the session record [\#3550](https://github.com/aklivity/zilla/pull/3550) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): keep persistent inbound state off Kafka on a stored session [\#3551](https://github.com/aklivity/zilla/pull/3551) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): serialize pipelined qos 2 publishes [\#3553](https://github.com/aklivity/zilla/pull/3553) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): restart a cursor filter conjunction at the largest condition result [\#3554](https://github.com/aklivity/zilla/pull/3554) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): hold a qos 2 publish until the session offsets exist [\#3555](https://github.com/aklivity/zilla/pull/3555) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): initialize the cache client cursor when a filter change arrives before the reply opens [\#3557](https://github.com/aklivity/zilla/pull/3557) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): build the cache server fetch flush extension once per progress [\#3558](https://github.com/aklivity/zilla/pull/3558) ([jfallows](https://github.com/jfallows))
- docs\(engine\): clarify the store expiration mode [\#3559](https://github.com/aklivity/zilla/pull/3559) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): end the sessions stream after a will or expiry signal on abort [\#3560](https://github.com/aklivity/zilla/pull/3560) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): defer control packets while a subscribe publish is fragmented [\#3562](https://github.com/aklivity/zilla/pull/3562) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): replay each buffered subscribe message with its own flags [\#3563](https://github.com/aklivity/zilla/pull/3563) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): deliver message following an expired single-frame message [\#3564](https://github.com/aklivity/zilla/pull/3564) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): coalesce cache produce notifications between cache client and server [\#3566](https://github.com/aklivity/zilla/pull/3566) ([jfallows](https://github.com/jfallows))

## [2.7.1](https://github.com/aklivity/zilla/tree/2.7.1) (2026-11-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.7.0...2.7.1)

**Merged pull requests:**

- perf\(common-json\): copy plain string runs into the output and release steps behind the window [\#3286](https://github.com/aklivity/zilla/pull/3286) ([jfallows](https://github.com/jfallows))

## [2.7.0](https://github.com/aklivity/zilla/tree/2.7.0) (2026-11-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.6.0...2.7.0)

**Fixed bugs:**

- common-protobuf: parser needs the whole nested message, packed block or segment resident in one input window [\#3032](https://github.com/aklivity/zilla/issues/3032) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Engine worker crash: KafkaCacheClientProduceFan credits a released budget slot \(IndexOutOfBoundsException index=-56 in DefaultBudgetCreditor.credit\) — FLUSH path lacks \#1303's guard [\#2179](https://github.com/aklivity/zilla/issues/2179) ([joelmsanto](https://github.com/joelmsanto))
- binding-llm: llm\(client\) conveys the model as the circuit scope to http\(client\) [\#2722](https://github.com/aklivity/zilla/issues/2722) ([jfallows](https://github.com/jfallows))
- binding-llm: proxy fallback for complete requests [\#2800](https://github.com/aklivity/zilla/issues/2800) ([jfallows](https://github.com/jfallows))
- binding-http: circuit breaker and Retry-After handling in http\(client\) [\#2801](https://github.com/aklivity/zilla/issues/2801) ([jfallows](https://github.com/jfallows))
- engine: typed structured configuration properties via JsonPropertyDef [\#2806](https://github.com/aklivity/zilla/issues/2806) ([jfallows](https://github.com/jfallows))
- binding-llm: llm\(server\) resolves its route by dialect and model, as llm\(proxy\) does [\#2807](https://github.com/aklivity/zilla/issues/2807) ([jfallows](https://github.com/jfallows))
- feat\(engine\): atomic increment and multi-key get and delete on the store [\#2960](https://github.com/aklivity/zilla/issues/2960) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: NPE in MqttKafkaSessionFactory.doData via KafkaSessionStream.sendExpirySignal when a stalled first CONNECT disconnects [\#3120](https://github.com/aklivity/zilla/issues/3120) ([jfallows](https://github.com/jfallows))
- mqtt: Maximum Packet Size and publish QoS limit leak across connections on a worker [\#3129](https://github.com/aklivity/zilla/issues/3129) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: CONNACK omits Maximum QoS when QoS 2 publish is disabled [\#3130](https://github.com/aklivity/zilla/issues/3130) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: Message Expiry Interval is compared as milliseconds instead of seconds [\#3131](https://github.com/aklivity/zilla/issues/3131) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: zero-byte retained PUBLISH does not remove the retained message [\#3132](https://github.com/aklivity/zilla/issues/3132) ([jfallows](https://github.com/jfallows))
- mqtt: MQTT 3.1.1 Clean Session=0 does not keep session state, and session expiry conversion overflows [\#3133](https://github.com/aklivity/zilla/issues/3133) ([jfallows](https://github.com/jfallows))
- mqtt: Retain Handling 1 is treated as Retain Handling 2 [\#3151](https://github.com/aklivity/zilla/issues/3151) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: RETAIN flag on retained replay and live delivery does not follow the spec [\#3152](https://github.com/aklivity/zilla/issues/3152) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: retained replay on a later SUBSCRIBE omits the per-QoS and No Local conditions [\#3153](https://github.com/aklivity/zilla/issues/3153) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: report retained as unsupported and raise an event when the retained topic is not compacted [\#3158](https://github.com/aklivity/zilla/issues/3158) ([jfallows](https://github.com/jfallows))
- mqtt: PUBACK or PUBREC with a failure reason code is treated as success [\#3164](https://github.com/aklivity/zilla/issues/3164) ([jfallows](https://github.com/jfallows))
- mqtt: acknowledgement with an unknown packet id causes a null dereference [\#3165](https://github.com/aklivity/zilla/issues/3165) ([jfallows](https://github.com/jfallows))
- mqtt: pending acknowledgements are tracked per stream sequence, not per connection packet id [\#3166](https://github.com/aklivity/zilla/issues/3166) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: per-worker offset maps in the subscribe factory are shared across clients [\#3167](https://github.com/aklivity/zilla/issues/3167) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: retained replay filter bookkeeping is not aligned with the per-filter flags of the messages stream [\#3172](https://github.com/aklivity/zilla/issues/3172) ([jfallows](https://github.com/jfallows))
- binding-kafka: add OffsetDelete \(v0\) wire codecs to the public api package [\#3173](https://github.com/aklivity/zilla/issues/3173) ([jfallows](https://github.com/jfallows))
- mqtt: a failed PUBLISH on MQTT 5 should get a failure PUBACK or PUBREC, not close the connection [\#3175](https://github.com/aklivity/zilla/issues/3175) ([jfallows](https://github.com/jfallows))
- mqtt: an unroutable or unauthorized filter should get a per-filter SUBACK failure code, not close the connection [\#3177](https://github.com/aklivity/zilla/issues/3177) ([jfallows](https://github.com/jfallows))
- binding-kafka: cache\_client and cache\_server should pass raw API request streams through to the client binding [\#3183](https://github.com/aklivity/zilla/issues/3183) ([jfallows](https://github.com/jfallows))
- common-json: make the parser's carried state compact and savable so one parser can serve many streams [\#3192](https://github.com/aklivity/zilla/issues/3192) ([jfallows](https://github.com/jfallows))
- binding-kafka: address a raw API request stream to a specific broker by broker id [\#3195](https://github.com/aklivity/zilla/issues/3195) ([jfallows](https://github.com/jfallows))
- engine: k3po zilla extension cannot assert the affinity of an individual stream \(read option zilla:affinity\) [\#3199](https://github.com/aklivity/zilla/issues/3199) ([jfallows](https://github.com/jfallows))
- mqtt: answer a filter that no route authorizes the same way as a filter that no route matches [\#3207](https://github.com/aklivity/zilla/issues/3207) ([jfallows](https://github.com/jfallows))
- mqtt-kafka: a filter that no mqtt-kafka route matches is granted in the SUBACK but never delivered [\#3208](https://github.com/aklivity/zilla/issues/3208) ([jfallows](https://github.com/jfallows))
- mqtt: cover QoS 2 publish acknowledgements across topics with interleaved application acknowledgements [\#3209](https://github.com/aklivity/zilla/issues/3209) ([jfallows](https://github.com/jfallows))
- binding-kafka: cache pass-through factories should propagate the caller's affinity to the exit stream [\#3210](https://github.com/aklivity/zilla/issues/3210) ([jfallows](https://github.com/jfallows))
- binding-kafka: cover an unsupported API version choice on a raw API stream through the cache bindings [\#3211](https://github.com/aklivity/zilla/issues/3211) ([jfallows](https://github.com/jfallows))
- binding-kafka: add application server scripts for the broker-addressed API request scenarios [\#3212](https://github.com/aklivity/zilla/issues/3212) ([jfallows](https://github.com/jfallows))
- binding-kafka: refresh the broker table before answering a raw API stream addressed to an unknown broker id [\#3213](https://github.com/aklivity/zilla/issues/3213) ([jfallows](https://github.com/jfallows))
- mqtt: a malformed SUBSCRIBE \(QoS 3, reserved option bits, no payload, packet id 0, invalid Subscription Identifier\) is not rejected [\#3216](https://github.com/aklivity/zilla/issues/3216) ([jfallows](https://github.com/jfallows))
- mqtt: re-subscribing to the same filter adds a second subscription instead of replacing the first [\#3217](https://github.com/aklivity/zilla/issues/3217) ([jfallows](https://github.com/jfallows))
- mqtt: SUBACK always grants the requested QoS and the maximum.qos setting has no effect on it [\#3218](https://github.com/aklivity/zilla/issues/3218) ([jfallows](https://github.com/jfallows))
- mqtt: Subscription Identifier delivery misses identifiers for later filters and for client-chosen values [\#3219](https://github.com/aklivity/zilla/issues/3219) ([jfallows](https://github.com/jfallows))
- mqtt: UNSUBSCRIBE may truncate a fragmented PUBLISH still in flight on the stream it empties [\#3220](https://github.com/aklivity/zilla/issues/3220) ([jfallows](https://github.com/jfallows))
- mqtt: a SUBSCRIBE that cannot be parsed is not rejected as a Malformed Packet [\#3241](https://github.com/aklivity/zilla/issues/3241) ([jfallows](https://github.com/jfallows))
- flyweight-maven-plugin: a generated union's tryWrap and wrap accept a discriminator that is not a member of the union [\#3246](https://github.com/aklivity/zilla/issues/3246) ([jfallows](https://github.com/jfallows))
- mqtt: decode every property block with tryWrap and answer a property that does not parse as a Malformed Packet [\#3247](https://github.com/aklivity/zilla/issues/3247) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- fix\(binding-kafka\): reset produce members when the cache client fan reply closes [\#2204](https://github.com/aklivity/zilla/pull/2204) ([ankitk-me](https://github.com/ankitk-me))
- Add JSON property definition support with schema validation [\#2808](https://github.com/aklivity/zilla/pull/2808) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): resolve llm server route by dialect and model [\#2809](https://github.com/aklivity/zilla/pull/2809) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): keep queued HTTP/1.1 requests queued while an exchange is in flight [\#2812](https://github.com/aklivity/zilla/pull/2812) ([ankitk-me](https://github.com/ankitk-me))
- fix\(binding-llm\): decode openai/rs members that precede type [\#2813](https://github.com/aklivity/zilla/pull/2813) ([jfallows](https://github.com/jfallows))
- test\(binding-mcp-openapi\): cover catalog overlay and deprecated peer overlay [\#2831](https://github.com/aklivity/zilla/pull/2831) ([jfallows](https://github.com/jfallows))
- ci: reuse Maven build cache across pull request builds [\#2836](https://github.com/aklivity/zilla/pull/2836) ([jfallows](https://github.com/jfallows))
- build: opt shaded and image modules out of the build cache [\#2842](https://github.com/aklivity/zilla/pull/2842) ([jfallows](https://github.com/jfallows))
- ci: run only the examples affected by a pull request [\#2843](https://github.com/aklivity/zilla/pull/2843) ([jfallows](https://github.com/jfallows))
- ci: analyze with CodeQL build-mode none [\#2846](https://github.com/aklivity/zilla/pull/2846) ([jfallows](https://github.com/jfallows))
- ci: select inspect.schema only for spec and inspect command changes [\#2847](https://github.com/aklivity/zilla/pull/2847) ([jfallows](https://github.com/jfallows))
- build: make shaded modules build cache safe [\#2849](https://github.com/aklivity/zilla/pull/2849) ([jfallows](https://github.com/jfallows))
- build\(incubator\): drop commons-cli from the aggregator NOTICE [\#2851](https://github.com/aklivity/zilla/pull/2851) ([jfallows](https://github.com/jfallows))
- ci: select examples only from rebuilt modules and changed examples [\#2852](https://github.com/aklivity/zilla/pull/2852) ([jfallows](https://github.com/jfallows))
- ci: select examples from rebuilt modules for aggregator pom changes [\#2853](https://github.com/aklivity/zilla/pull/2853) ([jfallows](https://github.com/jfallows))
- ci: follow rebuilt modules for lines added to the image module wiring [\#2854](https://github.com/aklivity/zilla/pull/2854) ([jfallows](https://github.com/jfallows))
- build: stop tracking Python bytecode [\#2855](https://github.com/aklivity/zilla/pull/2855) ([jfallows](https://github.com/jfallows))
- build: complete the declared dependencies of spec and metrics modules for the build cache [\#2859](https://github.com/aklivity/zilla/pull/2859) ([jfallows](https://github.com/jfallows))
- build: add an enforcer rule requiring declared plugin dependencies [\#2860](https://github.com/aklivity/zilla/pull/2860) ([jfallows](https://github.com/jfallows))
- ci: keep the Maven build cache in a registry instead of the actions cache [\#2866](https://github.com/aklivity/zilla/pull/2866) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add resolveAffinityId to map a key hash to an affinity [\#2896](https://github.com/aklivity/zilla/pull/2896) ([jfallows](https://github.com/jfallows))
- refactor\(binding-llm\): per-direction cleanup and decoder-state lookahead for the llm factories [\#2902](https://github.com/aklivity/zilla/pull/2902) ([jfallows](https://github.com/jfallows))
- refactor\(examples\): split mcp.proxy into peer examples [\#2916](https://github.com/aklivity/zilla/pull/2916) ([jfallows](https://github.com/jfallows))
- ci: map resolver expressions and core models when selecting examples [\#2917](https://github.com/aklivity/zilla/pull/2917) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): fix h2c failures under load with binding-llm [\#2927](https://github.com/aklivity/zilla/pull/2927) ([jfallows](https://github.com/jfallows))
- fix\(binding-proxy\): route host/CIDR matching through the configured resolver [\#2936](https://github.com/aklivity/zilla/pull/2936) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): extract pluggable JsonTokenizer SPI [\#2940](https://github.com/aklivity/zilla/pull/2940) ([jfallows](https://github.com/jfallows))
- fix\(manager\): grant jdk.internal.misc opens via manifest instead of avoiding it in common-json [\#2942](https://github.com/aklivity/zilla/pull/2942) ([jfallows](https://github.com/jfallows))
- ci: prune untagged build cache versions after publishing [\#2944](https://github.com/aklivity/zilla/pull/2944) ([jfallows](https://github.com/jfallows))
- ci: move workflow actions to node24, bound job runtimes, pin runner images [\#2945](https://github.com/aklivity/zilla/pull/2945) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): discard DATA on a closed h2 stream without advancing by a stale length [\#2946](https://github.com/aklivity/zilla/pull/2946) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): complete h2c upgrade and size h2 flow control from the protocol [\#2947](https://github.com/aklivity/zilla/pull/2947) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): h2c handover slot overrun and h2 client and server split reserved frames [\#2948](https://github.com/aklivity/zilla/pull/2948) ([ankitk-me](https://github.com/ankitk-me))
- fix\(binding-http\): decline an h2c upgrade whose HTTP2-Settings are invalid and cover the upgrade fallback paths [\#2949](https://github.com/aklivity/zilla/pull/2949) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add circuitId to Begin frame [\#2951](https://github.com/aklivity/zilla/pull/2951) ([jfallows](https://github.com/jfallows))
- feat\(engine\)!: atomic increment, replace and multi-key get and delete on the store [\#2969](https://github.com/aklivity/zilla/pull/2969) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add StreamState for the stream lifecycle bitmask [\#2983](https://github.com/aklivity/zilla/pull/2983) ([jfallows](https://github.com/jfallows))
- refactor\(incubator\): align stream state semantics with StreamState [\#2984](https://github.com/aklivity/zilla/pull/2984) ([jfallows](https://github.com/jfallows))
- refactor\(incubator\): migrate to engine StreamState [\#2985](https://github.com/aklivity/zilla/pull/2985) ([jfallows](https://github.com/jfallows))
- refactor\(binding-http,binding-http-kafka,binding-grpc,binding-grpc-kafka,binding-kafka-grpc\): use engine StreamState [\#2986](https://github.com/aklivity/zilla/pull/2986) ([jfallows](https://github.com/jfallows))
- feat\(engine\): allow reply ABORT before reply BEGIN [\#2987](https://github.com/aklivity/zilla/pull/2987) ([jfallows](https://github.com/jfallows))
- refactor\(binding-tcp,binding-tls,binding-ws,binding-proxy\): align state classes with StreamState semantics [\#2988](https://github.com/aklivity/zilla/pull/2988) ([jfallows](https://github.com/jfallows))
- refactor\(binding-tcp,binding-tls,binding-ws,binding-proxy\): migrate to engine StreamState [\#2989](https://github.com/aklivity/zilla/pull/2989) ([jfallows](https://github.com/jfallows))
- refactor\(binding-llm\): derive deferred end from closing state instead of dedicated bits [\#2990](https://github.com/aklivity/zilla/pull/2990) ([jfallows](https://github.com/jfallows))
- test\(specs\): make the reply begin explicit before write abort [\#2991](https://github.com/aklivity/zilla/pull/2991) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mcp\*\): align local stream state classes with StreamState semantics [\#2992](https://github.com/aklivity/zilla/pull/2992) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): circuit breaker and Retry-After handling in http client [\#2993](https://github.com/aklivity/zilla/pull/2993) ([jfallows](https://github.com/jfallows))
- refactor\(binding-llm\): migrate to engine StreamState [\#2994](https://github.com/aklivity/zilla/pull/2994) ([jfallows](https://github.com/jfallows))
- fix\(binding-asyncapi\): align AsyncapiState reply open with StreamState semantics [\#2995](https://github.com/aklivity/zilla/pull/2995) ([jfallows](https://github.com/jfallows))
- refactor\(binding-asyncapi,binding-openapi,binding-openapi-asyncapi\): migrate to engine StreamState [\#2996](https://github.com/aklivity/zilla/pull/2996) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mcp\*\): replace local state classes with StreamState [\#2997](https://github.com/aklivity/zilla/pull/2997) ([jfallows](https://github.com/jfallows))
- refactor\(binding-kafka\): align KafkaState with shared stream state semantics [\#2998](https://github.com/aklivity/zilla/pull/2998) ([jfallows](https://github.com/jfallows))
- fix\(runtime\): align mqtt, mqtt-kafka, sse, sse-kafka, filesystem, http-filesystem and fan state classes with StreamState [\#2999](https://github.com/aklivity/zilla/pull/2999) ([jfallows](https://github.com/jfallows))
- feat\(binding-tcp,binding-tls,binding-ws,binding-proxy\): carry the sender's stream state in every frame [\#3000](https://github.com/aklivity/zilla/pull/3000) ([jfallows](https://github.com/jfallows))
- refactor\(runtime\): replace mqtt, mqtt-kafka, sse, sse-kafka, filesystem, http-filesystem and fan state classes with StreamState [\#3001](https://github.com/aklivity/zilla/pull/3001) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): proxy fallback for complete requests [\#3002](https://github.com/aklivity/zilla/pull/3002) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): cover the deferred end orderings [\#3003](https://github.com/aklivity/zilla/pull/3003) ([jfallows](https://github.com/jfallows))
- feat\(incubator\): carry the sender's stream state in frames [\#3004](https://github.com/aklivity/zilla/pull/3004) ([jfallows](https://github.com/jfallows))
- refactor\(binding-kafka\): replace KafkaState with engine StreamState [\#3005](https://github.com/aklivity/zilla/pull/3005) ([jfallows](https://github.com/jfallows))
- feat\(binding-tcp,binding-tls,binding-proxy\): allow reply ABORT before reply BEGIN [\#3006](https://github.com/aklivity/zilla/pull/3006) ([jfallows](https://github.com/jfallows))
- feat\(binding-http,binding-http-kafka,binding-grpc,binding-grpc-kafka,binding-kafka-grpc\): pass stream state in frames [\#3007](https://github.com/aklivity/zilla/pull/3007) ([jfallows](https://github.com/jfallows))
- feat\(binding-asyncapi,binding-openapi,binding-openapi-asyncapi\): carry stream state in frames [\#3008](https://github.com/aklivity/zilla/pull/3008) ([jfallows](https://github.com/jfallows))
- feat\(engine\): carry the sender's stream state in the frame [\#3009](https://github.com/aklivity/zilla/pull/3009) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): carry the sender's stream state in every frame [\#3012](https://github.com/aklivity/zilla/pull/3012) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\*\): carry the sender's stream state in frames [\#3013](https://github.com/aklivity/zilla/pull/3013) ([jfallows](https://github.com/jfallows))
- fix\(binding-grpc\): propagate a reply abort that precedes the reply begin [\#3014](https://github.com/aklivity/zilla/pull/3014) ([jfallows](https://github.com/jfallows))
- fix\(binding-asyncapi,binding-openapi,binding-openapi-asyncapi\): propagate reply abort before reply begin [\#3015](https://github.com/aklivity/zilla/pull/3015) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): scope the circuit of llm\(client\) exit streams to the model [\#3016](https://github.com/aklivity/zilla/pull/3016) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka-grpc\): produce the error when the grpc reply aborts before its begin [\#3017](https://github.com/aklivity/zilla/pull/3017) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mcp\*\): forward reply ABORT without forcing a reply BEGIN [\#3018](https://github.com/aklivity/zilla/pull/3018) ([jfallows](https://github.com/jfallows))
- fix\(binding-grpc-kafka\): abort the grpc reply when the kafka reply aborts before its begin [\#3020](https://github.com/aklivity/zilla/pull/3020) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): do not force a reply begin before a reply abort without served identity [\#3021](https://github.com/aklivity/zilla/pull/3021) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): pass the stream state in every frame [\#3022](https://github.com/aklivity/zilla/pull/3022) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): send reply abort without a reply begin [\#3023](https://github.com/aklivity/zilla/pull/3023) ([jfallows](https://github.com/jfallows))
- feat\(runtime\): carry the stream state in frames written by mqtt, mqtt-kafka, sse, sse-kafka, filesystem, http-filesystem and fan [\#3024](https://github.com/aklivity/zilla/pull/3024) ([jfallows](https://github.com/jfallows))
- fix\(runtime\): tolerate a reply abort before the reply begin in mqtt, mqtt-kafka, sse, sse-kafka, filesystem, http-filesystem and fan [\#3025](https://github.com/aklivity/zilla/pull/3025) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): reduce per-request allocation in llm server, proxy and client [\#3030](https://github.com/aklivity/zilla/pull/3030) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): offer h2c upgrade on plain tcp client connections [\#3031](https://github.com/aklivity/zilla/pull/3031) ([ankitk-me](https://github.com/ankitk-me))
- fix\(common-protobuf\): consume nested messages, packed blocks and segments across input windows [\#3033](https://github.com/aklivity/zilla/pull/3033) ([jfallows](https://github.com/jfallows))
- test\(engine\): add EngineBench harness and echo, proxy and llm server benchmarks [\#3034](https://github.com/aklivity/zilla/pull/3034) ([jfallows](https://github.com/jfallows))
- fix: cancel in-flight async work on detach \(classifier-presidio, binding-filesystem\) [\#3037](https://github.com/aklivity/zilla/pull/3037) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add filter.exclude to the test exporter options [\#3039](https://github.com/aklivity/zilla/pull/3039) ([jfallows](https://github.com/jfallows))
- fix\(engine\): saturate maxIdleCount instead of overflowing int [\#3040](https://github.com/aklivity/zilla/pull/3040) ([jfallows](https://github.com/jfallows))
- fix\(binding-proxy\): acknowledge forwarded bytes when relaying window credit [\#3041](https://github.com/aklivity/zilla/pull/3041) ([jfallows](https://github.com/jfallows))
- fix\(engine\): handle initial abort and end while the test binding awaits authorization [\#3042](https://github.com/aklivity/zilla/pull/3042) ([jfallows](https://github.com/jfallows))
- docs\(agents\): one IT class per component, one method per scenario [\#3043](https://github.com/aklivity/zilla/pull/3043) ([jfallows](https://github.com/jfallows))
- fix\(manager\): keep descriptor resolution deterministic and fail on unreadable descriptors [\#3044](https://github.com/aklivity/zilla/pull/3044) ([jfallows](https://github.com/jfallows))
- fix\(classifier-presidio\): await in-flight analyze dispatch when closing the handler [\#3046](https://github.com/aklivity/zilla/pull/3046) ([jfallows](https://github.com/jfallows))
- fix\(engine\): release stream ids and budget handles when streams end [\#3047](https://github.com/aklivity/zilla/pull/3047) ([jfallows](https://github.com/jfallows))
- fix\(embedding-openai\): dispatch completions onto the worker and await them when closing the handler [\#3048](https://github.com/aklivity/zilla/pull/3048) ([jfallows](https://github.com/jfallows))
- feat\(engine\)!: require frame state from every writer [\#3051](https://github.com/aklivity/zilla/pull/3051) ([jfallows](https://github.com/jfallows))
- fix\(engine\): release the reply registration when the initial stream is rejected [\#3052](https://github.com/aklivity/zilla/pull/3052) ([jfallows](https://github.com/jfallows))
- fix\(embedding-openai\): close the HttpClient when the last embedding is detached [\#3053](https://github.com/aklivity/zilla/pull/3053) ([jfallows](https://github.com/jfallows))
- perf\(common-json\): read string values in place and deliver keys and numbers whole [\#3054](https://github.com/aklivity/zilla/pull/3054) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): defer root controls while openai/ccs messages are open [\#3055](https://github.com/aklivity/zilla/pull/3055) ([ankitk-me](https://github.com/ankitk-me))
- test\(binding-http\): add EngineBench benchmarks [\#3062](https://github.com/aklivity/zilla/pull/3062) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): decode the h1 request head without per-header strings [\#3063](https://github.com/aklivity/zilla/pull/3063) ([jfallows](https://github.com/jfallows))
- test\(binding-tcp\): add EngineBench benchmarks [\#3065](https://github.com/aklivity/zilla/pull/3065) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): stop copying request headers per client request [\#3066](https://github.com/aklivity/zilla/pull/3066) ([jfallows](https://github.com/jfallows))
- test\(binding-tls\): add EngineBench benchmarks for server and client [\#3068](https://github.com/aklivity/zilla/pull/3068) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): collect decoded h2 headers without a String per header [\#3069](https://github.com/aklivity/zilla/pull/3069) ([jfallows](https://github.com/jfallows))
- fix\(binding-tls\): cap the application window at the encode slot capacity [\#3070](https://github.com/aklivity/zilla/pull/3070) ([jfallows](https://github.com/jfallows))
- fix\(binding-tls\): release the network proxy extension once the client has used it [\#3071](https://github.com/aklivity/zilla/pull/3071) ([jfallows](https://github.com/jfallows))
- perf\(binding-tcp\): resolve the accepted route with a loop [\#3072](https://github.com/aklivity/zilla/pull/3072) ([jfallows](https://github.com/jfallows))
- perf\(binding-tcp\): set socket options only when enabled [\#3073](https://github.com/aklivity/zilla/pull/3073) ([jfallows](https://github.com/jfallows))
- perf\(binding-tcp\): read shutdown of each direction from the stream state [\#3074](https://github.com/aklivity/zilla/pull/3074) ([jfallows](https://github.com/jfallows))
- perf\(binding-tcp\): share the network handlers across connections [\#3075](https://github.com/aklivity/zilla/pull/3075) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): encode h2 headers without a lambda and lookup per header [\#3077](https://github.com/aklivity/zilla/pull/3077) ([jfallows](https://github.com/jfallows))
- perf\(binding-tls\): remember the server alias chosen for a handshake [\#3079](https://github.com/aklivity/zilla/pull/3079) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): resolve routes and clients without streams or fresh strings [\#3080](https://github.com/aklivity/zilla/pull/3080) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): frame h1 chunks without a hex string per fragment [\#3081](https://github.com/aklivity/zilla/pull/3081) ([jfallows](https://github.com/jfallows))
- perf\(binding-tls\): hold the proxy extension at the head of the decode slot [\#3082](https://github.com/aklivity/zilla/pull/3082) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): find a terminator after a repeated first byte [\#3083](https://github.com/aklivity/zilla/pull/3083) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): encode h1 trailers into the sent buffer [\#3084](https://github.com/aklivity/zilla/pull/3084) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): forward h2 request trailers [\#3085](https://github.com/aklivity/zilla/pull/3085) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): keep an h2 authority that has no port [\#3086](https://github.com/aklivity/zilla/pull/3086) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): answer 431 when an h1 header field is too large [\#3087](https://github.com/aklivity/zilla/pull/3087) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): verify request content length instead of capping the request window [\#3088](https://github.com/aklivity/zilla/pull/3088) ([jfallows](https://github.com/jfallows))
- perf\(common-json\): read an escaped document where it lies [\#3089](https://github.com/aklivity/zilla/pull/3089) ([jfallows](https://github.com/jfallows))
- perf\(common-agrona\): do not allocate a segment for an empty buffer [\#3090](https://github.com/aklivity/zilla/pull/3090) ([jfallows](https://github.com/jfallows))
- refactor\(binding-llm\): resume a tool transform with one mask bit per emit [\#3091](https://github.com/aklivity/zilla/pull/3091) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): reduce allocation per openai server exchange [\#3092](https://github.com/aklivity/zilla/pull/3092) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): hold captured values as typed scalars and verdicts [\#3093](https://github.com/aklivity/zilla/pull/3093) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): add openai client EngineBench benchmark [\#3094](https://github.com/aklivity/zilla/pull/3094) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): add llm proxy EngineBench benchmark [\#3095](https://github.com/aklivity/zilla/pull/3095) ([jfallows](https://github.com/jfallows))
- perf\(binding-http\): decode h1 client response head from bytes [\#3097](https://github.com/aklivity/zilla/pull/3097) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): skip vertical tab and form feed before h1 server header value [\#3098](https://github.com/aklivity/zilla/pull/3098) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): remove the responses dialect's per-stream scratch arrays [\#3105](https://github.com/aklivity/zilla/pull/3105) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): hand text to the generator as chars in the remaining dialects [\#3108](https://github.com/aklivity/zilla/pull/3108) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): benchmark the server and client of every llm dialect [\#3121](https://github.com/aklivity/zilla/pull/3121) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): size default maximum connections from worker capacity [\#3124](https://github.com/aklivity/zilla/pull/3124) ([ankitk-me](https://github.com/ankitk-me))
- refactor\(common-json\): report token spans and scope markers through the tokenizer SPI [\#3126](https://github.com/aklivity/zilla/pull/3126) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): scope maximum packet size and publish qos max to the connection [\#3135](https://github.com/aklivity/zilla/pull/3135) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): advertise maximum qos when qos 2 publish is disabled [\#3136](https://github.com/aklivity/zilla/pull/3136) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): compare message expiry interval in seconds [\#3137](https://github.com/aklivity/zilla/pull/3137) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): guard expiry signal when the kafka session stream is not established [\#3138](https://github.com/aklivity/zilla/pull/3138) ([jfallows](https://github.com/jfallows))
- fix\(incubator\): list common-lang in the incubator NOTICE [\#3139](https://github.com/aklivity/zilla/pull/3139) ([jfallows](https://github.com/jfallows))
- fix\(binding-tls\): leave key caching to the vault that owns the keys [\#3140](https://github.com/aklivity/zilla/pull/3140) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): merge anthropic and gemini usage without the object model [\#3141](https://github.com/aklivity/zilla/pull/3141) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): forward text to the provider as the app wrote it [\#3142](https://github.com/aklivity/zilla/pull/3142) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): stream anthropic and gemini text without per-stream buffering [\#3143](https://github.com/aklivity/zilla/pull/3143) ([jfallows](https://github.com/jfallows))
- perf\(binding-llm\): hold one pending event in the anthropic server [\#3144](https://github.com/aklivity/zilla/pull/3144) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): remove the retained message on a zero-byte retained publish [\#3146](https://github.com/aklivity/zilla/pull/3146) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): keep the session for mqtt 3.1.1 clean session 0 [\#3147](https://github.com/aklivity/zilla/pull/3147) ([jfallows](https://github.com/jfallows))
- fix\(binding-pgsql\): guard application end when the stream was not opened [\#3149](https://github.com/aklivity/zilla/pull/3149) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): apply qos and no local conditions to retained replay on filter change [\#3159](https://github.com/aklivity/zilla/pull/3159) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): send retained messages for retain handling 1 only on a new subscription [\#3160](https://github.com/aklivity/zilla/pull/3160) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): set retain on retained replay and on live delivery as the spec requires [\#3161](https://github.com/aklivity/zilla/pull/3161) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): report retained as unsupported when the retained topic is not compacted [\#3162](https://github.com/aklivity/zilla/pull/3162) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): end the qos 2 flow on a pubrec failure reason code [\#3176](https://github.com/aklivity/zilla/pull/3176) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer an acknowledgement with an unknown packet id without failing [\#3179](https://github.com/aklivity/zilla/pull/3179) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): keep subscribe offset bookkeeping per client and per stream [\#3180](https://github.com/aklivity/zilla/pull/3180) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): add OffsetDelete v0 wire codecs [\#3181](https://github.com/aklivity/zilla/pull/3181) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): resolve retained replay subscription ids per filter [\#3182](https://github.com/aklivity/zilla/pull/3182) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): discard the session offsets record at session expiry [\#3184](https://github.com/aklivity/zilla/pull/3184) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): pass raw api request streams through the cache bindings [\#3185](https://github.com/aklivity/zilla/pull/3185) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): key pending acknowledgements per publish stream [\#3186](https://github.com/aklivity/zilla/pull/3186) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\): answer a failed mqtt 5 publish with a failure PUBACK or PUBREC [\#3190](https://github.com/aklivity/zilla/pull/3190) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer an unroutable filter with a per-filter suback failure [\#3191](https://github.com/aklivity/zilla/pull/3191) ([jfallows](https://github.com/jfallows))
- perf\(common-json\): pack the container path and derive return states instead of keeping two stacks [\#3194](https://github.com/aklivity/zilla/pull/3194) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): save and restore the parser state at a clean boundary [\#3196](https://github.com/aklivity/zilla/pull/3196) ([jfallows](https://github.com/jfallows))
- test\(common-json\): benchmark one parser per stream against a shared parser that saves and restores [\#3197](https://github.com/aklivity/zilla/pull/3197) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): connect an api request stream to the broker named by its affinity [\#3198](https://github.com/aklivity/zilla/pull/3198) ([jfallows](https://github.com/jfallows))
- feat\(engine\): assert the affinity of a stream with read option zilla:affinity [\#3200](https://github.com/aklivity/zilla/pull/3200) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): move the column back with the position when a consumer leaves part of a fragment [\#3201](https://github.com/aklivity/zilla/pull/3201) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): delete the group offsets of the session on clean start [\#3202](https://github.com/aklivity/zilla/pull/3202) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): mark and rewind the generator [\#3214](https://github.com/aklivity/zilla/pull/3214) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka\): pair the broker-addressed api request application clients with servers [\#3215](https://github.com/aklivity/zilla/pull/3215) ([jfallows](https://github.com/jfallows))
- test\(binding-kafka\): cover an unsupported api version choice through the cache bindings [\#3221](https://github.com/aklivity/zilla/pull/3221) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): propagate the caller affinity through cache pass-through exits [\#3222](https://github.com/aklivity/zilla/pull/3222) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): answer an unresolved subscribe filter or publish acknowledgement with 0x80 [\#3223](https://github.com/aklivity/zilla/pull/3223) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): cover qos 2 publish acknowledgements across topics [\#3224](https://github.com/aklivity/zilla/pull/3224) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject a malformed SUBSCRIBE [\#3225](https://github.com/aklivity/zilla/pull/3225) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): complete a fragmented publish before unsubscribe is acknowledged [\#3226](https://github.com/aklivity/zilla/pull/3226) ([jfallows](https://github.com/jfallows))
- perf\(common-json\): bulk copy of plain string content in JsonGeneratorEx [\#3228](https://github.com/aklivity/zilla/pull/3228) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): answer a filter that no route matches with a per-filter suback failure [\#3231](https://github.com/aklivity/zilla/pull/3231) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): refresh the broker table before answering an unknown broker id [\#3232](https://github.com/aklivity/zilla/pull/3232) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): cap the granted subscribe QoS at the maximum QoS [\#3233](https://github.com/aklivity/zilla/pull/3233) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): replace the subscription when a filter is subscribed again [\#3234](https://github.com/aklivity/zilla/pull/3234) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): deliver client-chosen Subscription Identifiers as chosen [\#3235](https://github.com/aklivity/zilla/pull/3235) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): cover SUBSCRIBE with a valid then a rejected filter [\#3240](https://github.com/aklivity/zilla/pull/3240) ([jfallows](https://github.com/jfallows))
- test\(binding-mqtt\): rename subscribe.reject.missing.packet.id to omitted and expect Malformed Packet [\#3242](https://github.com/aklivity/zilla/pull/3242) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): reject SUBSCRIBE that cannot be parsed as Malformed Packet [\#3244](https://github.com/aklivity/zilla/pull/3244) ([jfallows](https://github.com/jfallows))
- fix\(flyweight\): union tryWrap returns null and wrap throws when the kind is not a member [\#3248](https://github.com/aklivity/zilla/pull/3248) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): decode every property block with tryWrap and answer a property that does not parse as Malformed Packet [\#3249](https://github.com/aklivity/zilla/pull/3249) ([jfallows](https://github.com/jfallows))

## [2.6.0](https://github.com/aklivity/zilla/tree/2.6.0) (2026-10-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.5.0...2.6.0)

**Closed issues:**

- binding-llm: classifier-based guardrail models retain their own overlap [\#2737](https://github.com/aklivity/zilla/issues/2737) ([jfallows](https://github.com/jfallows))
- binding-llm: gemini dialect [\#2742](https://github.com/aklivity/zilla/issues/2742) ([jfallows](https://github.com/jfallows))
- binding-llm: openai/responses dialect [\#2743](https://github.com/aklivity/zilla/issues/2743) ([jfallows](https://github.com/jfallows))
- binding-llm: gemini dialect rejects role "model" after parts in a contents entry [\#2754](https://github.com/aklivity/zilla/issues/2754) ([jfallows](https://github.com/jfallows))
- binding-llm: gemini dialect cannot route a model identifier containing a colon [\#2756](https://github.com/aklivity/zilla/issues/2756) ([jfallows](https://github.com/jfallows))
- binding-llm: dialect-scoped server options through binding extensions [\#2767](https://github.com/aklivity/zilla/issues/2767) ([jfallows](https://github.com/jfallows))
- binding-llm: `x:` namespace for control and section members shared by more than one dialect [\#2771](https://github.com/aklivity/zilla/issues/2771) ([jfallows](https://github.com/jfallows))
- binding-llm: promote sampling and length members to `x:` [\#2772](https://github.com/aklivity/zilla/issues/2772) ([jfallows](https://github.com/jfallows))
- binding-llm: promote `tool_choice` and `parallel_tool_calls` to `x:` [\#2773](https://github.com/aklivity/zilla/issues/2773) ([jfallows](https://github.com/jfallows))
- binding-llm: promote `response_format` to `x:` [\#2774](https://github.com/aklivity/zilla/issues/2774) ([jfallows](https://github.com/jfallows))
- binding-llm: promote reasoning controls to `x:` and add model capability options [\#2775](https://github.com/aklivity/zilla/issues/2775) ([jfallows](https://github.com/jfallows))
- binding-llm: promote `user` and `service_tier` to `x:` [\#2776](https://github.com/aklivity/zilla/issues/2776) ([jfallows](https://github.com/jfallows))
- binding-llm: carry block-level members inline in section payloads [\#2777](https://github.com/aklivity/zilla/issues/2777) ([jfallows](https://github.com/jfallows))
- binding-llm: group request-level control members and lift leaves out of native containers [\#2778](https://github.com/aklivity/zilla/issues/2778) ([jfallows](https://github.com/jfallows))
- binding-llm: a client applies the legality rule itself instead of relying on the upstream [\#2779](https://github.com/aklivity/zilla/issues/2779) ([jfallows](https://github.com/jfallows))
- llm: control `openai` APIs \(`chat/completions`, `responses`\) per server, client and route [\#2792](https://github.com/aklivity/zilla/issues/2792) ([jfallows](https://github.com/jfallows))
- binding-llm: anthropic server can lose a held cache breakpoint when the request prefix shifts by a few bytes [\#2794](https://github.com/aklivity/zilla/issues/2794) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-llm\): control section for non-section members, remove dialect frames [\#2748](https://github.com/aklivity/zilla/pull/2748) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): gemini dialect [\#2749](https://github.com/aklivity/zilla/pull/2749) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): optional space after event stream field names via content-type parameter [\#2750](https://github.com/aklivity/zilla/pull/2750) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): gemini request to another dialect keeps its begin extension and tool schema [\#2752](https://github.com/aklivity/zilla/pull/2752) ([jfallows](https://github.com/jfallows))
- feat\(model-classify\): classify streamed values in windows with model-owned overlap [\#2753](https://github.com/aklivity/zilla/pull/2753) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): decode gemini role after parts [\#2755](https://github.com/aklivity/zilla/pull/2755) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): route gemini model identifiers containing a colon [\#2757](https://github.com/aklivity/zilla/pull/2757) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): lowercase type names in every nested gemini tool schema [\#2758](https://github.com/aklivity/zilla/pull/2758) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): lowercase gemini tool schema types independent of the default locale [\#2759](https://github.com/aklivity/zilla/pull/2759) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): dialect-scoped client options and request-level attributes [\#2760](https://github.com/aklivity/zilla/pull/2760) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): add the Responses API to the openai dialect [\#2761](https://github.com/aklivity/zilla/pull/2761) ([jfallows](https://github.com/jfallows))
- feat\(probes\): llm compatibility probes for the openai dialect [\#2763](https://github.com/aklivity/zilla/pull/2763) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): section ranges and in-place text guardrails [\#2766](https://github.com/aklivity/zilla/pull/2766) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): dialect-scoped server options through binding extensions [\#2768](https://github.com/aklivity/zilla/pull/2768) ([jfallows](https://github.com/jfallows))
- feat\(metrics-llm\): add request and response model telemetry attributes [\#2769](https://github.com/aklivity/zilla/pull/2769) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): guard tool call arguments and media data, keep ranges across transforming guardrails [\#2770](https://github.com/aklivity/zilla/pull/2770) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): add x: namespace for members shared across dialects [\#2780](https://github.com/aklivity/zilla/pull/2780) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): group adjacent request members into one control section [\#2781](https://github.com/aklivity/zilla/pull/2781) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): promote sampling and length members to x: [\#2782](https://github.com/aklivity/zilla/pull/2782) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): promote tool\_choice and parallel\_tool\_calls to x: [\#2783](https://github.com/aklivity/zilla/pull/2783) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): promote response\_format to x: [\#2784](https://github.com/aklivity/zilla/pull/2784) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): promote reasoning controls to x: and add model capability options [\#2785](https://github.com/aklivity/zilla/pull/2785) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): promote user and service\_tier to x: [\#2786](https://github.com/aklivity/zilla/pull/2786) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): carry block-level members inline in section payloads [\#2787](https://github.com/aklivity/zilla/pull/2787) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): apply the legality rule in the client from capability options [\#2788](https://github.com/aklivity/zilla/pull/2788) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): relay streamed guardrail output before the section ends [\#2789](https://github.com/aklivity/zilla/pull/2789) ([jfallows](https://github.com/jfallows))
- feat\(engine\): report the trailing text a detector could not rule out [\#2791](https://github.com/aklivity/zilla/pull/2791) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): carry grouped and many control members without loss [\#2793](https://github.com/aklivity/zilla/pull/2793) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): keep the held cache breakpoint of an anthropic section across input windows [\#2795](https://github.com/aklivity/zilla/pull/2795) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): control openai APIs \(chat/completions, responses\) per server, client and route [\#2796](https://github.com/aklivity/zilla/pull/2796) ([jfallows](https://github.com/jfallows))

## [2.5.0](https://github.com/aklivity/zilla/tree/2.5.0) (2026-10-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.7...2.5.0)

**Fixed bugs:**

- Engine config watcher stops reloading after a no-op change \(WatchKey never reset\) [\#2624](https://github.com/aklivity/zilla/issues/2624) ([akrambek](https://github.com/akrambek))
- mcp-kafka: consume data frames use INIT and FIN flag values that are swapped relative to the stream frame flags [\#2649](https://github.com/aklivity/zilla/issues/2649) ([jfallows](https://github.com/jfallows))
- binding-llm: openai client rejects a system instruction that follows the messages [\#2739](https://github.com/aklivity/zilla/issues/2739) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- binding-llm.spec: llm.idl — LlmBeginEx, LlmDataEx, LlmFlushEx union [\#2476](https://github.com/aklivity/zilla/issues/2476) ([jfallows](https://github.com/jfallows))
- binding-llm: module scaffold \(incubator, @Incubating LlmBindingInfo\) [\#2477](https://github.com/aklivity/zilla/issues/2477) ([jfallows](https://github.com/jfallows))
- binding-llm: LlmContentDecoderSpi internal SPI, keyed by content-type [\#2478](https://github.com/aklivity/zilla/issues/2478) ([jfallows](https://github.com/jfallows))
- binding-llm: LlmDialectFactorySpi / LlmDialect exported SPI [\#2480](https://github.com/aklivity/zilla/issues/2480) ([jfallows](https://github.com/jfallows))
- binding-llm: canonical event vocabulary \(block-lifecycle skeleton, choice index, token detail\) [\#2481](https://github.com/aklivity/zilla/issues/2481) ([jfallows](https://github.com/jfallows))
- binding-llm: event sequence mapper \(stateful, cardinality-changing, lookahead\) [\#2482](https://github.com/aklivity/zilla/issues/2482) ([jfallows](https://github.com/jfallows))
- llm server: dialect detection \(path + header signals, fixed-dialect mode\) [\#2483](https://github.com/aklivity/zilla/issues/2483) ([jfallows](https://github.com/jfallows))
- llm server: framing decode and forward, annotate LlmBeginEx.dialect [\#2484](https://github.com/aklivity/zilla/issues/2484) ([jfallows](https://github.com/jfallows))
- llm client: endpoint config \(options.server\) [\#2485](https://github.com/aklivity/zilla/issues/2485) ([jfallows](https://github.com/jfallows))
- llm client: dialect comparison, conditional decoder→encoder chaining [\#2486](https://github.com/aklivity/zilla/issues/2486) ([jfallows](https://github.com/jfallows))
- zilla.yaml JSON schema for llm server/client options \(openai-scoped\) [\#2488](https://github.com/aklivity/zilla/issues/2488) ([jfallows](https://github.com/jfallows))
- llm: config validation tests [\#2489](https://github.com/aklivity/zilla/issues/2489) ([jfallows](https://github.com/jfallows))
- llm: mock OpenAI backend \(test fixture\) [\#2490](https://github.com/aklivity/zilla/issues/2490) ([jfallows](https://github.com/jfallows))
- llm: round-trip identity test, openai → openai [\#2491](https://github.com/aklivity/zilla/issues/2491) ([jfallows](https://github.com/jfallows))
- dialect: anthropic — detection, content-type, request/response transforms [\#2492](https://github.com/aklivity/zilla/issues/2492) ([jfallows](https://github.com/jfallows))
- llm: mock Anthropic backend \(test fixture\) [\#2493](https://github.com/aklivity/zilla/issues/2493) ([jfallows](https://github.com/jfallows))
- llm: round-trip identity test, anthropic → anthropic [\#2494](https://github.com/aklivity/zilla/issues/2494) ([jfallows](https://github.com/jfallows))
- llm: cross-dialect integration tests, openai ↔ anthropic [\#2495](https://github.com/aklivity/zilla/issues/2495) ([jfallows](https://github.com/jfallows))
- llm: documented-lossiness tests \(n>1, logprobs, input\_tokens\) [\#2496](https://github.com/aklivity/zilla/issues/2496) ([jfallows](https://github.com/jfallows))
- llm: update JSON schema + docs to cover cross-dialect translation [\#2497](https://github.com/aklivity/zilla/issues/2497) ([jfallows](https://github.com/jfallows))
- llm server: options.authorization guard support \(inbound\) [\#2498](https://github.com/aklivity/zilla/issues/2498) ([jfallows](https://github.com/jfallows))
- llm client: options.authorization guard support, incl. {credentials} pass-through [\#2499](https://github.com/aklivity/zilla/issues/2499) ([jfallows](https://github.com/jfallows))
- examples/llm.proxy: chained llm server + llm client, openai ↔ anthropic, CI-verified [\#2500](https://github.com/aklivity/zilla/issues/2500) ([jfallows](https://github.com/jfallows))
- binding-llm: export LlmContentDecoderSpi \(internal → public\) for external dialect codecs [\#2501](https://github.com/aklivity/zilla/issues/2501) ([jfallows](https://github.com/jfallows))
- llm proxy: route on LlmBeginEx.model, extracted at llm server via bounded JsonPath \(design\) [\#2502](https://github.com/aklivity/zilla/issues/2502) ([jfallows](https://github.com/jfallows))
- binding-llm: extract token usage across dialects \(SPI hook + wire shape\) [\#2586](https://github.com/aklivity/zilla/issues/2586) ([jfallows](https://github.com/jfallows))
- metrics-llm: token, interaction and latency metrics for binding-llm [\#2587](https://github.com/aklivity/zilla/issues/2587) ([jfallows](https://github.com/jfallows))
- binding-llm/openai dialect: token usage extraction [\#2588](https://github.com/aklivity/zilla/issues/2588) ([jfallows](https://github.com/jfallows))
- binding-llm/anthropic dialect: token usage extraction [\#2589](https://github.com/aklivity/zilla/issues/2589) ([jfallows](https://github.com/jfallows))
- binding-llm: replace LlmFlushEx union + event mapper with uniform DATA + LlmDataEx, driven directly by common-json [\#2596](https://github.com/aklivity/zilla/issues/2596) ([jfallows](https://github.com/jfallows))
- binding-llm: emit token-usage metrics via a metrics-llm module [\#2605](https://github.com/aklivity/zilla/issues/2605) ([jfallows](https://github.com/jfallows))
- binding-llm: signal request/response failure on the llm stream \(RESET/ABORT with error\), declare dialect content types [\#2607](https://github.com/aklivity/zilla/issues/2607) ([jfallows](https://github.com/jfallows))
- binding-llm.spec: wire contract for the canonical stream [\#2633](https://github.com/aklivity/zilla/issues/2633) ([jfallows](https://github.com/jfallows))
- binding-llm: canonical section stream, with OpenAI as the reference dialect [\#2634](https://github.com/aklivity/zilla/issues/2634) ([jfallows](https://github.com/jfallows))
- binding-llm: anthropic dialect on the canonical stream [\#2635](https://github.com/aklivity/zilla/issues/2635) ([jfallows](https://github.com/jfallows))
- binding-llm: canonical section attributes [\#2637](https://github.com/aklivity/zilla/issues/2637) ([jfallows](https://github.com/jfallows))
- binding-llm: dialect extensions carried with canonical sections [\#2638](https://github.com/aklivity/zilla/issues/2638) ([jfallows](https://github.com/jfallows))
- binding-llm: cross-dialect legality and explicit drops [\#2639](https://github.com/aklivity/zilla/issues/2639) ([jfallows](https://github.com/jfallows))
- binding-llm: routing and fallback in llm\(proxy\) [\#2640](https://github.com/aklivity/zilla/issues/2640) ([jfallows](https://github.com/jfallows))
- binding-llm: guardrail stage pipeline in llm\(proxy\) [\#2641](https://github.com/aklivity/zilla/issues/2641) ([jfallows](https://github.com/jfallows))
- Return JsonValue from GuardHandler.attribute and add JsonStrings unwrap helpers [\#2646](https://github.com/aklivity/zilla/issues/2646) ([jfallows](https://github.com/jfallows))
- common-yaml: configure duplicate-key handling with the standard JsonConfig.KEY\_STRATEGY [\#2652](https://github.com/aklivity/zilla/issues/2652) ([jfallows](https://github.com/jfallows))
- common-jwt: construct a Jwk directly from a java.security.PublicKey [\#2658](https://github.com/aklivity/zilla/issues/2658) ([jfallows](https://github.com/jfallows))
- common-json: scoped escape events for stringified JSON values [\#2665](https://github.com/aklivity/zilla/issues/2665) ([jfallows](https://github.com/jfallows))
- engine: compose ModelPipeline stages and declare determinism [\#2683](https://github.com/aklivity/zilla/issues/2683) ([jfallows](https://github.com/jfallows))
- model-json, model-avro, model-protobuf: decoder pipeline identity\(\) is false until the first value arrives [\#2684](https://github.com/aklivity/zilla/issues/2684) ([jfallows](https://github.com/jfallows))
- Add classifier engine concept: SPI and top-level `classifiers` config [\#2686](https://github.com/aklivity/zilla/issues/2686) ([jfallows](https://github.com/jfallows))
- Add `model: classify` to reject values by classifier labels [\#2687](https://github.com/aklivity/zilla/issues/2687) ([jfallows](https://github.com/jfallows))
- Add `classifier-semantic`: label values by embedding similarity to exemplar phrases [\#2688](https://github.com/aklivity/zilla/issues/2688) ([jfallows](https://github.com/jfallows))
- Add `classifier-patterns`: label values by regular expression and entropy [\#2689](https://github.com/aklivity/zilla/issues/2689) ([jfallows](https://github.com/jfallows))
- Add `classifier-presidio`: label personal data using a Presidio analyzer [\#2690](https://github.com/aklivity/zilla/issues/2690) ([jfallows](https://github.com/jfallows))
- Remove incubator `model-vector` in favor of `model: classify` and `classifier-semantic` [\#2694](https://github.com/aklivity/zilla/issues/2694) ([jfallows](https://github.com/jfallows))
- binding-llm: emit the same section stream for streaming and non-streaming responses [\#2735](https://github.com/aklivity/zilla/issues/2735) ([jfallows](https://github.com/jfallows))
- binding-llm: canonical payloads for tool, server tool and media sections [\#2736](https://github.com/aklivity/zilla/issues/2736) ([jfallows](https://github.com/jfallows))
- binding-llm: tool-call and server-tool-call canonical payload as an object [\#2741](https://github.com/aklivity/zilla/issues/2741) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-llm.spec\): define llm.idl stream extension types [\#2505](https://github.com/aklivity/zilla/pull/2505) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): module scaffold with Incubating LlmBindingInfo [\#2552](https://github.com/aklivity/zilla/pull/2552) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): LlmContentDecoderSpi internal SPI, keyed by content-type [\#2553](https://github.com/aklivity/zilla/pull/2553) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): LlmDialectFactorySpi / LlmDialect exported SPI [\#2556](https://github.com/aklivity/zilla/pull/2556) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): canonical event vocabulary — choice index, token detail [\#2557](https://github.com/aklivity/zilla/pull/2557) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): event sequence mapper for anthropic and openai dialects [\#2558](https://github.com/aklivity/zilla/pull/2558) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): dialect detection dispatcher and fixed-dialect config [\#2568](https://github.com/aklivity/zilla/pull/2568) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): server framing decode and forward [\#2569](https://github.com/aklivity/zilla/pull/2569) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): llm client endpoint config \(options.server\) [\#2570](https://github.com/aklivity/zilla/pull/2570) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): llm client dialect comparison, conditional decoder→encoder chaining [\#2571](https://github.com/aklivity/zilla/pull/2571) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm.conf\): scope kind:server options schema to dialect only [\#2573](https://github.com/aklivity/zilla/pull/2573) ([jfallows](https://github.com/jfallows))
- test\(binding-llm.conf\): close remaining llm config validation gaps [\#2574](https://github.com/aklivity/zilla/pull/2574) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): k3po fixtures for real dialect:openai backend [\#2576](https://github.com/aklivity/zilla/pull/2576) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): round-trip identity coverage, openai server → openai client [\#2577](https://github.com/aklivity/zilla/pull/2577) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): anthropic dialect — detection, request/response transforms [\#2578](https://github.com/aklivity/zilla/pull/2578) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): round-trip identity coverage, anthropic → anthropic [\#2581](https://github.com/aklivity/zilla/pull/2581) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): cross-dialect openai↔anthropic ITs on llm client [\#2582](https://github.com/aklivity/zilla/pull/2582) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): assert documented cross-dialect lossiness to Anthropic [\#2584](https://github.com/aklivity/zilla/pull/2584) ([jfallows](https://github.com/jfallows))
- Add ModelRejection enum to categorize pipeline rejection reasons [\#2585](https://github.com/aklivity/zilla/pull/2585) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): coherent, extensible dialect schema for cross-dialect translation [\#2590](https://github.com/aklivity/zilla/pull/2590) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): llm server options.authorization guard support [\#2591](https://github.com/aklivity/zilla/pull/2591) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): llm client options.authorization guard support [\#2592](https://github.com/aklivity/zilla/pull/2592) ([jfallows](https://github.com/jfallows))
- feat\(examples/llm.proxy\): add llm\(server\)/llm\(client\) dialect-translation example [\#2595](https://github.com/aklivity/zilla/pull/2595) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): llm\(proxy\) — route on dialect/model [\#2598](https://github.com/aklivity/zilla/pull/2598) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): llm server/client/proxy — OpenAI↔Anthropic translation via JsonPipeline [\#2599](https://github.com/aklivity/zilla/pull/2599) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): extract token usage across OpenAI/Anthropic dialects [\#2600](https://github.com/aklivity/zilla/pull/2600) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): export LlmContentCodecSpi for external content-type codecs [\#2601](https://github.com/aklivity/zilla/pull/2601) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): outbound request signing + cross-dialect response dispatch through LlmDialect [\#2603](https://github.com/aklivity/zilla/pull/2603) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): let a dialect outside this module extend LlmUsageExtractTransform [\#2604](https://github.com/aklivity/zilla/pull/2604) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): signal request and response failure on the llm stream [\#2608](https://github.com/aklivity/zilla/pull/2608) ([jfallows](https://github.com/jfallows))
- feat\(metrics-llm\): record llm token usage, duration and active requests [\#2611](https://github.com/aklivity/zilla/pull/2611) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm.conf\): reject llm config properties the binding ignores [\#2618](https://github.com/aklivity/zilla/pull/2618) ([jfallows](https://github.com/jfallows))
- feat\(`binding-http-filesystem`\): resolve guarded identity and attributes in with.path; reject dot segments [\#2623](https://github.com/aklivity/zilla/pull/2623) ([akrambek](https://github.com/akrambek))
- fix\(engine, filesystem-http\): reset config watch keys after every event [\#2625](https://github.com/aklivity/zilla/pull/2625) ([akrambek](https://github.com/akrambek))
- engine: report running config etag and config applied/rejected events [\#2626](https://github.com/aklivity/zilla/pull/2626) ([akrambek](https://github.com/akrambek))
- ci\(codeql\): skip zpm resolve in the autobuild [\#2627](https://github.com/aklivity/zilla/pull/2627) ([jfallows](https://github.com/jfallows))
- refactor\(binding-llm\): remove dead data-URL handler and response-direction dialect transforms [\#2628](https://github.com/aklivity/zilla/pull/2628) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm.conf\): tighten llm config schema \(proxy options, client server URL, shared authorization\) [\#2629](https://github.com/aklivity/zilla/pull/2629) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm.conf\): use the common http\(s\) URL pattern for the llm client server [\#2630](https://github.com/aklivity/zilla/pull/2630) ([jfallows](https://github.com/jfallows))
- fix\(engine\): test guard resolves no identity or attributes for unauthorized sessions [\#2631](https://github.com/aklivity/zilla/pull/2631) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm.spec\): wire contract for the canonical stream [\#2644](https://github.com/aklivity/zilla/pull/2644) ([jfallows](https://github.com/jfallows))
- feat\(common-jwt\): replace jose4j with modular common-jwt in guard-jwt [\#2648](https://github.com/aklivity/zilla/pull/2648) ([jfallows](https://github.com/jfallows))
- refactor\(engine\): add Flags helper for data frame flags [\#2651](https://github.com/aklivity/zilla/pull/2651) ([jfallows](https://github.com/jfallows))
- feat\(common-yaml\): configure duplicate-key handling with JsonConfig.KEY\_STRATEGY [\#2653](https://github.com/aklivity/zilla/pull/2653) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): use INIT and FIN data flags for fragmented consume result [\#2654](https://github.com/aklivity/zilla/pull/2654) ([jfallows](https://github.com/jfallows))
- feat\(engine\): test guard injects identity and credentials for unauthorized sessions [\#2656](https://github.com/aklivity/zilla/pull/2656) ([jfallows](https://github.com/jfallows))
- fix\(engine\): test binding preauthorizes with the stream's authorization [\#2657](https://github.com/aklivity/zilla/pull/2657) ([jfallows](https://github.com/jfallows))
- feat\(common-jwt\): construct a Jwk directly from a java.security.PublicKey [\#2659](https://github.com/aklivity/zilla/pull/2659) ([jfallows](https://github.com/jfallows))
- feat\(engine\)!: return JsonValue from GuardHandler.attribute [\#2660](https://github.com/aklivity/zilla/pull/2660) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): canonical section stream with openai as the reference dialect [\#2662](https://github.com/aklivity/zilla/pull/2662) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): anthropic dialect on the canonical section stream [\#2663](https://github.com/aklivity/zilla/pull/2663) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): canonical section attributes [\#2664](https://github.com/aklivity/zilla/pull/2664) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): scoped escape events for stringified JSON values [\#2668](https://github.com/aklivity/zilla/pull/2668) ([jfallows](https://github.com/jfallows))
- fix\(manager\): declare the modules ZpmInstallTest resolves as test dependencies [\#2669](https://github.com/aklivity/zilla/pull/2669) ([jfallows](https://github.com/jfallows))
- fix\(manager\): regenerate NOTICE [\#2670](https://github.com/aklivity/zilla/pull/2670) ([jfallows](https://github.com/jfallows))
- fix\(manager\): keep slf4j-api on the compile classpath [\#2671](https://github.com/aklivity/zilla/pull/2671) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): carry dialect data as dialect frames [\#2672](https://github.com/aklivity/zilla/pull/2672) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): event stream framing for text/event-stream, used by binding-sse [\#2673](https://github.com/aklivity/zilla/pull/2673) ([jfallows](https://github.com/jfallows))
- model-core: grow an expandable target instead of reporting OVERFLOW [\#2674](https://github.com/aklivity/zilla/pull/2674) ([ankitk-me](https://github.com/ankitk-me))
- feat\(binding-http\): retry field and utf-8 validation in event stream framing [\#2676](https://github.com/aklivity/zilla/pull/2676) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): uptake http event stream framing [\#2677](https://github.com/aklivity/zilla/pull/2677) ([jfallows](https://github.com/jfallows))
- fix\(common-agrona\): honor the wrap offset in putStringWithoutLengthUtf8 [\#2678](https://github.com/aklivity/zilla/pull/2678) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): cross-dialect legality for dialect frames and sections [\#2679](https://github.com/aklivity/zilla/pull/2679) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): fall back to the next model in llm\(proxy\) routes [\#2680](https://github.com/aklivity/zilla/pull/2680) ([jfallows](https://github.com/jfallows))
- test\(binding-llm\): consolidate the transform and response scenarios and add the user-video section [\#2681](https://github.com/aklivity/zilla/pull/2681) ([jfallows](https://github.com/jfallows))
- feat\(metrics-llm\): record llm interactions, time to first token and incomplete usage, with guarded attributes [\#2682](https://github.com/aklivity/zilla/pull/2682) ([jfallows](https://github.com/jfallows))
- fix\(model\): report decoder identity from supply time [\#2685](https://github.com/aklivity/zilla/pull/2685) ([jfallows](https://github.com/jfallows))
- fix\(engine\): resolve embedding ids when processing a namespace [\#2695](https://github.com/aklivity/zilla/pull/2695) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add classifier engine concept [\#2696](https://github.com/aklivity/zilla/pull/2696) ([jfallows](https://github.com/jfallows))
- feat\(model-classify\): add model classify to reject values by classifier labels [\#2697](https://github.com/aklivity/zilla/pull/2697) ([jfallows](https://github.com/jfallows))
- feat\(classifier-semantic\): label values by embedding similarity to exemplar phrases [\#2699](https://github.com/aklivity/zilla/pull/2699) ([jfallows](https://github.com/jfallows))
- feat\(classifier-patterns\): label values by regular expression and entropy [\#2700](https://github.com/aklivity/zilla/pull/2700) ([jfallows](https://github.com/jfallows))
- feat\(classifier-presidio\): label personal data using a Presidio analyzer [\#2701](https://github.com/aklivity/zilla/pull/2701) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): refresh metadata for every topic after a leader change [\#2702](https://github.com/aklivity/zilla/pull/2702) ([jfallows](https://github.com/jfallows))
- feat\(engine\): compose ModelPipeline stages and declare determinism [\#2703](https://github.com/aklivity/zilla/pull/2703) ([jfallows](https://github.com/jfallows))
- feat\(model-vector\)!: remove model-vector in favor of model classify and classifier-semantic [\#2704](https://github.com/aklivity/zilla/pull/2704) ([jfallows](https://github.com/jfallows))
- feat\(embedding-openai\): add OpenAI-compatible embedding provider [\#2705](https://github.com/aklivity/zilla/pull/2705) ([jfallows](https://github.com/jfallows))
- ci\(release\): validate release version is semantic up front [\#2708](https://github.com/aklivity/zilla/pull/2708) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): guardrail stages in llm proxy [\#2710](https://github.com/aklivity/zilla/pull/2710) ([jfallows](https://github.com/jfallows))
- fix\(tcp.echo.classify\): disable the gunicorn control socket in the presidio analyzer [\#2711](https://github.com/aklivity/zilla/pull/2711) ([jfallows](https://github.com/jfallows))
- feat\(embedding-glove\)!: remove embedding-glove [\#2712](https://github.com/aklivity/zilla/pull/2712) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): keep the pending separator trim across consecutive leading skips [\#2713](https://github.com/aklivity/zilla/pull/2713) ([jfallows](https://github.com/jfallows))
- chore\(docker-image\): sort zpm.json.template dependencies [\#2714](https://github.com/aklivity/zilla/pull/2714) ([jfallows](https://github.com/jfallows))
- feat\(classifier-presidio\): anonymize and deanonymize with scoped surrogates [\#2720](https://github.com/aklivity/zilla/pull/2720) ([jfallows](https://github.com/jfallows))
- feat: promote binding-llm, metrics-llm, model-classify and classifiers out of incubator [\#2721](https://github.com/aklivity/zilla/pull/2721) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): carry max output tokens across dialects [\#2724](https://github.com/aklivity/zilla/pull/2724) ([jfallows](https://github.com/jfallows))
- fix\(engine\): record exact histogram sum instead of deriving it from bucket limits [\#2725](https://github.com/aklivity/zilla/pull/2725) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): request usage upstream for openai streaming and honor the caller's choice [\#2726](https://github.com/aklivity/zilla/pull/2726) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): escape assistant reasoning text replayed into the openai response [\#2727](https://github.com/aklivity/zilla/pull/2727) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): convert or drop delimited reasoning in an assistant text section for another dialect [\#2729](https://github.com/aklivity/zilla/pull/2729) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): serve initialize on every proxy when a kind has nothing to store [\#2730](https://github.com/aklivity/zilla/pull/2730) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): preserve element keys that fragment across windows in scheme exclusion [\#2731](https://github.com/aklivity/zilla/pull/2731) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): gate same-dialect response decoding on reply credit per event [\#2732](https://github.com/aklivity/zilla/pull/2732) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): authorize before routing, detect on media type, preserve upstream error code and type [\#2733](https://github.com/aklivity/zilla/pull/2733) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): canonical payloads for tool, server tool and media sections [\#2738](https://github.com/aklivity/zilla/pull/2738) ([jfallows](https://github.com/jfallows))
- fix\(binding-llm\): write a system instruction that follows the messages in the openai client [\#2740](https://github.com/aklivity/zilla/pull/2740) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): carry tool-call arguments in a canonical object [\#2745](https://github.com/aklivity/zilla/pull/2745) ([jfallows](https://github.com/jfallows))
- feat\(binding-llm\): emit the same section stream for streaming and non-streaming responses [\#2746](https://github.com/aklivity/zilla/pull/2746) ([jfallows](https://github.com/jfallows))

## [2.4.7](https://github.com/aklivity/zilla/tree/2.4.7) (2026-09-30)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.6...2.4.7)

**Merged pull requests:**

- fix\(`binding-kafka`\): recover produce and fetch when a broker connection is lost [\#2621](https://github.com/aklivity/zilla/pull/2621) ([jfallows](https://github.com/jfallows))

## [2.4.6](https://github.com/aklivity/zilla/tree/2.4.6) (2026-09-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.5...2.4.6)

**Merged pull requests:**

- build: fix remote repository filter for maven.packages.aklivity.io [\#2613](https://github.com/aklivity/zilla/pull/2613) ([jfallows](https://github.com/jfallows))
- feat\(manager\): Maven repository ids and resolver configuration for zpm [\#2614](https://github.com/aklivity/zilla/pull/2614) ([jfallows](https://github.com/jfallows))

## [2.4.5](https://github.com/aklivity/zilla/tree/2.4.5) (2026-09-25)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.4...2.4.5)

**Merged pull requests:**

- feat\(manager,zpm-maven-plugin\): resolve zpm dependencies ahead of an offline install [\#2612](https://github.com/aklivity/zilla/pull/2612) ([jfallows](https://github.com/jfallows))

## [2.4.4](https://github.com/aklivity/zilla/tree/2.4.4) (2026-09-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.3...2.4.4)

**Closed issues:**

- engine: enhance test exporter to verify recorded metric values declaratively in k3po ITs [\#2606](https://github.com/aklivity/zilla/issues/2606) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- chore: mark two support/1.x kafka-cache fixes as no-merge [\#2602](https://github.com/aklivity/zilla/pull/2602) ([jfallows](https://github.com/jfallows))
- feat\(engine\): verify recorded metric values with the test exporter [\#2609](https://github.com/aklivity/zilla/pull/2609) ([jfallows](https://github.com/jfallows))
- fix\(manager\): honor --exclude-remote-repositories for import BOM repositories [\#2610](https://github.com/aklivity/zilla/pull/2610) ([jfallows](https://github.com/jfallows))

## [2.4.3](https://github.com/aklivity/zilla/tree/2.4.3) (2026-09-17)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.2...2.4.3)

**Merged pull requests:**

- fix\(engine\): synchronize EngineBoss.detachAll\(\) with boss thread [\#2579](https://github.com/aklivity/zilla/pull/2579) ([jfallows](https://github.com/jfallows))

## [2.4.2](https://github.com/aklivity/zilla/tree/2.4.2) (2026-09-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.1...2.4.2)

**Merged pull requests:**

- fix\(common-feature\): stop @Internal from leaking via version-string fallback [\#2566](https://github.com/aklivity/zilla/pull/2566) ([jfallows](https://github.com/jfallows))
- refactor\(engine.conf\): resolve qname once at engine load time via Config.Reference [\#2567](https://github.com/aklivity/zilla/pull/2567) ([jfallows](https://github.com/jfallows))

## [2.4.1](https://github.com/aklivity/zilla/tree/2.4.1) (2026-09-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.4.0...2.4.1)

**Implemented enhancements:**

- command-inspect: add `zilla inspect schema` to output the merged config JSON Schema [\#2562](https://github.com/aklivity/zilla/issues/2562) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- fix\(binding-mcp-openapi\): correct proxy exit schema and route filtering [\#2563](https://github.com/aklivity/zilla/pull/2563) ([jfallows](https://github.com/jfallows))
- feat\(engine.conf,command-inspect\): add zilla inspect schema command [\#2564](https://github.com/aklivity/zilla/pull/2564) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-openapi\): resolve exit per route instead of one binding-wide value [\#2565](https://github.com/aklivity/zilla/pull/2565) ([jfallows](https://github.com/jfallows))

## [2.4.0](https://github.com/aklivity/zilla/tree/2.4.0) (2026-09-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.3.0...2.4.0)

**Fixed bugs:**

- common-protobuf JSON codec doesn't unwrap well-known wrapper types [\#2411](https://github.com/aklivity/zilla/issues/2411) ([jfallows](https://github.com/jfallows))
- kafka cache\_server stops evicting segments permanently after all members disconnect [\#2446](https://github.com/aklivity/zilla/issues/2446) ([christophediprima](https://github.com/christophediprima))

**Closed issues:**

- Declare AvroModelExtFactorySpi and wire provider-supplied pipeline stages in avro model [\#1681](https://github.com/aklivity/zilla/issues/1681) ([jfallows](https://github.com/jfallows))
- Declare JsonModelExtFactorySpi and wire provider-supplied pipeline stages in json model [\#1682](https://github.com/aklivity/zilla/issues/1682) ([jfallows](https://github.com/jfallows))
- Declare ProtobufModelExtFactorySpi and wire provider-supplied pipeline stages in protobuf model [\#1683](https://github.com/aklivity/zilla/issues/1683) ([jfallows](https://github.com/jfallows))
- Support length-changing model transforms in kafka cache storage's produce path [\#1688](https://github.com/aklivity/zilla/issues/1688) ([jfallows](https://github.com/jfallows))
- Wire ModelEnvelope into kafka cache storage's read and write paths [\#1689](https://github.com/aklivity/zilla/issues/1689) ([jfallows](https://github.com/jfallows))
- Apply schema overlay at catalog entry resolution [\#2318](https://github.com/aklivity/zilla/issues/2318) ([jfallows](https://github.com/jfallows))
- engine: add ModelEnvelope for message metadata outside the value, exposed via ModelController [\#2384](https://github.com/aklivity/zilla/issues/2384) ([jfallows](https://github.com/jfallows))
- engine: supply ModelEnvelope per message, and expose it to a model's format-native transform stages [\#2389](https://github.com/aklivity/zilla/issues/2389) ([jfallows](https://github.com/jfallows))
- binding-mcp: add telemetry event for south-route cache-hydration failure [\#2391](https://github.com/aklivity/zilla/issues/2391) ([jfallows](https://github.com/jfallows))
- model-core: align bytes/string extension stages with the streaming stage design, and make them bidirectional [\#2393](https://github.com/aklivity/zilla/issues/2393) ([jfallows](https://github.com/jfallows))
- binding-tls: TlsClientFactory reply-direction ProxyBeginEx cannot convey the underlying network address [\#2407](https://github.com/aklivity/zilla/issues/2407) ([jfallows](https://github.com/jfallows))
- Retain and expose unrecognized schema-root properties, alongside existing field-level annotation retention [\#2415](https://github.com/aklivity/zilla/issues/2415) ([jfallows](https://github.com/jfallows))
- Make wrapped key material self-sufficient for unwrap — drop the explicit key-name parameter from SecretKeyManager/VaultHandler.unwrap [\#2416](https://github.com/aklivity/zilla/issues/2416) ([jfallows](https://github.com/jfallows))
- kafka cache storage: honor per-message authorization on the fetch path, not just at cache population [\#2423](https://github.com/aklivity/zilla/issues/2423) ([jfallows](https://github.com/jfallows))
- kafka cache storage: honor per-message authorization on the produce path, not the first producer's [\#2424](https://github.com/aklivity/zilla/issues/2424) ([jfallows](https://github.com/jfallows))
- MQTT CONNECT with a Will message crashes the whole engine \(JVM segfault\), not just the connection [\#2428](https://github.com/aklivity/zilla/issues/2428) ([sfr-oc](https://github.com/sfr-oc))
- binding-kafka: avoid per-stream heap accumulation buffer for produce-path trailer entries [\#2456](https://github.com/aklivity/zilla/issues/2456) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): options.cache config tree doesn't fold NamedConfig refs\(\) generically [\#2462](https://github.com/aklivity/zilla/issues/2462) ([jfallows](https://github.com/jfallows))
- model pipelines: XxxDiagnostic can't distinguish parse, validation, and transform failures [\#2465](https://github.com/aklivity/zilla/issues/2465) ([jfallows](https://github.com/jfallows))
- binding-mcp: kind: client should require exit \(or a route exit\) [\#2506](https://github.com/aklivity/zilla/issues/2506) ([jfallows](https://github.com/jfallows))
- binding-mcp: cache hydration failures are not diagnosable from binding.mcp.hydrate.failed alone [\#2508](https://github.com/aklivity/zilla/issues/2508) ([jfallows](https://github.com/jfallows))
- Merged produce window collapses on topics with more than one partition [\#2516](https://github.com/aklivity/zilla/issues/2516) ([sfr-oc](https://github.com/sfr-oc))
- Produce flush acknowledge is applied locally and never emitted as a window [\#2517](https://github.com/aklivity/zilla/issues/2517) ([sfr-oc](https://github.com/sfr-oc))
- Publish window granted upstream ignores the retained stream's credit [\#2518](https://github.com/aklivity/zilla/issues/2518) ([sfr-oc](https://github.com/sfr-oc))
- Engine worker terminates on a non-fetch merged flush on the session signal stream [\#2519](https://github.com/aklivity/zilla/issues/2519) ([sfr-oc](https://github.com/sfr-oc))
- Engine worker terminates when the session stream writes before its kafka stream is attached [\#2520](https://github.com/aklivity/zilla/issues/2520) ([sfr-oc](https://github.com/sfr-oc))
- PUBLISH payload decode reserves padding after the publish stream window is exhausted [\#2521](https://github.com/aklivity/zilla/issues/2521) ([sfr-oc](https://github.com/sfr-oc))
- Will message continuation read is not bounded by the declared payload length [\#2522](https://github.com/aklivity/zilla/issues/2522) ([sfr-oc](https://github.com/sfr-oc))
- mcp\(proxy\): routing and cache hydration ignore south routes' real server capabilities, defaulting to "serves everything" [\#2524](https://github.com/aklivity/zilla/issues/2524) ([jfallows](https://github.com/jfallows))
- MCP server binding never returns HTTP 404 for expired/unknown session, and default inactivity timeout is easy to exceed when interactive [\#2525](https://github.com/aklivity/zilla/issues/2525) ([jfallows](https://github.com/jfallows))
- kafka-connect MCP tool schemas for validate/update connector config omit connector-specific fields [\#2530](https://github.com/aklivity/zilla/issues/2530) ([jfallows](https://github.com/jfallows))
- mcp-kafka-connect: empty-body Kafka Connect responses \(202/204\) get mis-encoded as a hanging SSE stream [\#2531](https://github.com/aklivity/zilla/issues/2531) ([jfallows](https://github.com/jfallows))
- mcp-kafka: reset\_offsets hangs forever when target consumer group state is Dead [\#2532](https://github.com/aklivity/zilla/issues/2532) ([jfallows](https://github.com/jfallows))
- kafka\_sr\_\_delete\_subject tool schema has no 'permanent' parameter, so a subject can only ever be soft-deleted [\#2533](https://github.com/aklivity/zilla/issues/2533) ([jfallows](https://github.com/jfallows))
- binding-mcp-http: tool.summary template has no way to reference the response's own root value [\#2535](https://github.com/aklivity/zilla/issues/2535) ([jfallows](https://github.com/jfallows))
- kafka\_connect validate/update\_connector\_config: declared tool schema still omits connector-specific fields even though the fix landed functionally [\#2542](https://github.com/aklivity/zilla/issues/2542) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- build\(deps\): bump hono from 4.12.26 to 4.13.1 in /examples/mcp.proxy/url-elicit [\#2338](https://github.com/aklivity/zilla/pull/2338) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump ip-address from 10.2.0 to 10.5.0 in /examples/mcp.proxy/url-elicit [\#2354](https://github.com/aklivity/zilla/pull/2354) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump @hono/node-server from 1.19.14 to 1.19.17 in /examples/mcp.proxy/tools-list-client [\#2364](https://github.com/aklivity/zilla/pull/2364) ([dependabot[bot]](https://github.com/apps/dependabot))
- feat\(common-json,model-json,model-protobuf,model-avro\): schema overlay support [\#2375](https://github.com/aklivity/zilla/pull/2375) ([jfallows](https://github.com/jfallows))
- feat\(model-avro\): add AvroModelExt SPI for provider-supplied pipeline stages [\#2376](https://github.com/aklivity/zilla/pull/2376) ([jfallows](https://github.com/jfallows))
- fix\(model-avro,binding-kafka\): reserve enough Kafka cache capacity for values that expand during decode [\#2377](https://github.com/aklivity/zilla/pull/2377) ([jfallows](https://github.com/jfallows))
- docs: add rule for justifying changes to shared components [\#2378](https://github.com/aklivity/zilla/pull/2378) ([jfallows](https://github.com/jfallows))
- docs\(engine\): drop in-tree-consumer example from SPI PR neutrality rule [\#2379](https://github.com/aklivity/zilla/pull/2379) ([jfallows](https://github.com/jfallows))
- feat\(model-protobuf\): add ProtobufModelExt SPI for provider-supplied pipeline stages [\#2380](https://github.com/aklivity/zilla/pull/2380) ([jfallows](https://github.com/jfallows))
- test\(engine\): apply the configured value model as decoder on reply direction too [\#2381](https://github.com/aklivity/zilla/pull/2381) ([jfallows](https://github.com/jfallows))
- feat\(model-core\): add bytes/string models and ModelExtFactorySpi composition [\#2382](https://github.com/aklivity/zilla/pull/2382) ([jfallows](https://github.com/jfallows))
- fix\(model-avro\): fold installed extensions into the encoder pipeline too [\#2383](https://github.com/aklivity/zilla/pull/2383) ([jfallows](https://github.com/jfallows))
- feat\(model-json\): add JsonModelExtFactorySpi for provider-supplied pipeline stages [\#2385](https://github.com/aklivity/zilla/pull/2385) ([jfallows](https://github.com/jfallows))
- build\(deps\): bump @hono/node-server from 1.19.14 to 1.19.17 in /examples/mcp.proxy/url-elicit [\#2386](https://github.com/aklivity/zilla/pull/2386) ([dependabot[bot]](https://github.com/apps/dependabot))
- test\(model-avro\): drop unneeded ENGINE\_BUFFER\_SLOT\_CAPACITY override in AvroModelIT [\#2387](https://github.com/aklivity/zilla/pull/2387) ([jfallows](https://github.com/jfallows))
- fix\(engine\): emit terminal frame for a completed test-binding transform with zero produced bytes [\#2388](https://github.com/aklivity/zilla/pull/2388) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add ModelEnvelope, bound to a pipeline at supply time [\#2390](https://github.com/aklivity/zilla/pull/2390) ([jfallows](https://github.com/jfallows))
- fix\(examples\): make a failing example run diagnosable and pin the mcp.proxy everything server [\#2392](https://github.com/aklivity/zilla/pull/2392) ([jfallows](https://github.com/jfallows))
- feat\(common-avro,common-json,common-protobuf\): reach the metadata envelope from a format-native stage [\#2394](https://github.com/aklivity/zilla/pull/2394) ([jfallows](https://github.com/jfallows))
- feat\(model-core\): realign bytes/string extension stages with the streaming stage design, and make them bidirectional [\#2395](https://github.com/aklivity/zilla/pull/2395) ([jfallows](https://github.com/jfallows))
- feat\(engine\): generic named-config refs\(\) resolution, plus TestBinding authorization/envelope/secret-key support [\#2396](https://github.com/aklivity/zilla/pull/2396) ([jfallows](https://github.com/jfallows))
- Support wildcard-registered subjects in inline catalog [\#2397](https://github.com/aklivity/zilla/pull/2397) ([akrambek](https://github.com/akrambek))
- fix\(binding-kafka\): reconnect fetch/produce cache fanouts to the updated leader after NOT\_LEADER\_FOR\_PARTITION [\#2399](https://github.com/aklivity/zilla/pull/2399) ([jfallows](https://github.com/jfallows))
- Revert "Support wildcard-registered subjects in inline catalog" [\#2402](https://github.com/aklivity/zilla/pull/2402) ([jfallows](https://github.com/jfallows))
- feat\(engine\): worker/node affinity identity and deterministic mcp-session-id embedding [\#2403](https://github.com/aklivity/zilla/pull/2403) ([jfallows](https://github.com/jfallows))
- feat\(engine\): encapsulate label management in the Router SPI [\#2404](https://github.com/aklivity/zilla/pull/2404) ([jfallows](https://github.com/jfallows))
- feat\(model-protobuf\): resolve extension refs and thread authorization through the pipeline [\#2405](https://github.com/aklivity/zilla/pull/2405) ([jfallows](https://github.com/jfallows))
- refactor\(model-ext\): drop unused name\(\)/type\(\) surface from model extension SPIs [\#2406](https://github.com/aklivity/zilla/pull/2406) ([jfallows](https://github.com/jfallows))
- fix\(binding-tls\): merge net reply address into TlsClientFactory reply ProxyBeginEx [\#2408](https://github.com/aklivity/zilla/pull/2408) ([jfallows](https://github.com/jfallows))
- fix\(model-core\): forward named-config refs from BytesModelConfig/StringModelConfig [\#2409](https://github.com/aklivity/zilla/pull/2409) ([jfallows](https://github.com/jfallows))
- feat\(model-json\): support refs, attach\(\), and authorization [\#2410](https://github.com/aklivity/zilla/pull/2410) ([jfallows](https://github.com/jfallows))
- fix\(engine\): honor affinity's embedded worker index for routing [\#2412](https://github.com/aklivity/zilla/pull/2412) ([jfallows](https://github.com/jfallows))
- feat\(model-core\): expose the pipeline's authorization to transform stages [\#2413](https://github.com/aklivity/zilla/pull/2413) ([jfallows](https://github.com/jfallows))
- fix\(common-protobuf\): unwrap well-known wrapper types in JSON codec [\#2414](https://github.com/aklivity/zilla/pull/2414) ([jfallows](https://github.com/jfallows))
- feat\(vault\): drop keyName param from SecretKeyManager/VaultHandler unwrap [\#2417](https://github.com/aklivity/zilla/pull/2417) ([jfallows](https://github.com/jfallows))
- test\(engine\): add option zilla:redirectedId to k3po connect/accept [\#2418](https://github.com/aklivity/zilla/pull/2418) ([jfallows](https://github.com/jfallows))
- feat\(common-feature\): add @Internal, a permanent non-overridable visibility gate [\#2419](https://github.com/aklivity/zilla/pull/2419) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add RouteableContext\#supplyStore [\#2420](https://github.com/aklivity/zilla/pull/2420) ([jfallows](https://github.com/jfallows))
- feat\(engine\): embed cluster node id into worker-scoped ids [\#2421](https://github.com/aklivity/zilla/pull/2421) ([jfallows](https://github.com/jfallows))
- feat\(engine\): defer RouterContext.attach to run after registry bootstrap [\#2422](https://github.com/aklivity/zilla/pull/2422) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): use each producer stream's own authorization for cache encode [\#2425](https://github.com/aklivity/zilla/pull/2425) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): defer mcp\(client\) lifecycle connect until guard decides [\#2426](https://github.com/aklivity/zilla/pull/2426) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): settle a still-establishing toolkit client on reset/abort [\#2427](https://github.com/aklivity/zilla/pull/2427) ([jfallows](https://github.com/jfallows))
- feat\(engine\): let a Router own this instance's node identity [\#2430](https://github.com/aklivity/zilla/pull/2430) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): honor per-message authorization on the cache fetch path [\#2431](https://github.com/aklivity/zilla/pull/2431) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): keep serving other routes when one route errors during tools/prompts/resources list [\#2432](https://github.com/aklivity/zilla/pull/2432) ([jfallows](https://github.com/jfallows))
- test\(binding-mcp\): model the mcp\(client\) lifecycle preauthorize challenge [\#2433](https://github.com/aklivity/zilla/pull/2433) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): preserve request sequence on mcp\(client\) HttpStream end [\#2434](https://github.com/aklivity/zilla/pull/2434) ([jfallows](https://github.com/jfallows))
- Expose schema root properties [\#2435](https://github.com/aklivity/zilla/pull/2435) ([ReguiguiMohamed](https://github.com/ReguiguiMohamed))
- fix\(binding-mqtt\): preserve a deferred will payload across abort, decode error, and end [\#2436](https://github.com/aklivity/zilla/pull/2436) ([jfallows](https://github.com/jfallows))
- fix\(guard-jwt\): resolve credentials\(\) for a session minted on a different worker [\#2437](https://github.com/aklivity/zilla/pull/2437) ([jfallows](https://github.com/jfallows))
- ci\(release\): move docker buildx registry cache off the zilla image package [\#2440](https://github.com/aklivity/zilla/pull/2440) ([jfallows](https://github.com/jfallows))
- docs\(readme\): fix release badge to use GitHub releases, not raw tags [\#2441](https://github.com/aklivity/zilla/pull/2441) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): resolve lifecycle preauthorize races between connect and requests [\#2443](https://github.com/aklivity/zilla/pull/2443) ([jfallows](https://github.com/jfallows))
- test\(binding-mcp.spec\): complete peer-to-peer coverage for application and network scenarios [\#2444](https://github.com/aklivity/zilla/pull/2444) ([jfallows](https://github.com/jfallows))
- refactor\(binding-echo\): extract semantic-reject into model-vector [\#2445](https://github.com/aklivity/zilla/pull/2445) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): flush hydration registrants queued before a real preauthorize challenge [\#2447](https://github.com/aklivity/zilla/pull/2447) ([jfallows](https://github.com/jfallows))
- fix\(examples/mcp.proxy\): send a key with kafka\_\_produce\_message in verify.sh [\#2448](https://github.com/aklivity/zilla/pull/2448) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): decouple cache segment signals from stream identity [\#2449](https://github.com/aklivity/zilla/pull/2449) ([jfallows](https://github.com/jfallows))
- fix\(examples/mcp.proxy\): scope kafka-connect plugin.path to the one connector jar it needs [\#2450](https://github.com/aklivity/zilla/pull/2450) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): stream tool-call arguments, don't buffer them whole [\#2451](https://github.com/aklivity/zilla/pull/2451) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): make McpToolSearchIndex async [\#2452](https://github.com/aklivity/zilla/pull/2452) ([jfallows](https://github.com/jfallows))
- feat\(config-engine\): add BindingExtInfo, a nested-extension discovery mechanism for bindings [\#2453](https://github.com/aklivity/zilla/pull/2453) ([jfallows](https://github.com/jfallows))
- feat\(engine\): resolve OptionsConfig's own named references generically [\#2454](https://github.com/aklivity/zilla/pull/2454) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): wire ModelEnvelope into kafka cache storage's read and write paths [\#2455](https://github.com/aklivity/zilla/pull/2455) ([jfallows](https://github.com/jfallows))
- perf\(binding-kafka\): claim a block in the log file for produce-path trailer entries [\#2457](https://github.com/aklivity/zilla/pull/2457) ([jfallows](https://github.com/jfallows))
- refactor\(binding-kafka\): replace KafkaPipeline with ModelEnvelope-backed extraction [\#2458](https://github.com/aklivity/zilla/pull/2458) ([jfallows](https://github.com/jfallows))
- feat\(vault-filesystem\): graduate secrets options out of incubating [\#2459](https://github.com/aklivity/zilla/pull/2459) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): report SEARCH\_INDEX\_FAILED event when tool search index fails [\#2460](https://github.com/aklivity/zilla/pull/2460) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): stream value transforms directly into the cache, delete convertedFile [\#2461](https://github.com/aklivity/zilla/pull/2461) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): fold NamedConfig refs\(\) generically through options.cache [\#2463](https://github.com/aklivity/zilla/pull/2463) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): pluggable, composable cache.tools.eager policies [\#2464](https://github.com/aklivity/zilla/pull/2464) ([jfallows](https://github.com/jfallows))
- feat\(engine\): resolve named vault references inside a vault's own options [\#2466](https://github.com/aklivity/zilla/pull/2466) ([jfallows](https://github.com/jfallows))
- model pipelines: categorize rejections as parse, validation, or transform failures [\#2467](https://github.com/aklivity/zilla/pull/2467) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): add HYDRATE\_FAILED telemetry event for route-settle failures [\#2468](https://github.com/aklivity/zilla/pull/2468) ([jfallows](https://github.com/jfallows))
- fix\(engine\): join the worker thread before releasing its buffers on close [\#2469](https://github.com/aklivity/zilla/pull/2469) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump fast-uri from 3.1.3 to 3.1.7 in /examples/mcp.proxy/tools-list-client [\#2504](https://github.com/aklivity/zilla/pull/2504) ([dependabot[bot]](https://github.com/apps/dependabot))
- fix\(binding-mcp\): require exit for kind: client [\#2507](https://github.com/aklivity/zilla/pull/2507) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): attribute hydrate failures to a route and a real reason [\#2509](https://github.com/aklivity/zilla/pull/2509) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump fast-uri from 3.1.4 to 3.1.7 in /examples/mcp.proxy/resource-subscribe-client [\#2510](https://github.com/aklivity/zilla/pull/2510) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): Bump fast-uri from 3.1.2 to 3.1.7 in /examples/mcp.proxy/url-elicit [\#2511](https://github.com/aklivity/zilla/pull/2511) ([dependabot[bot]](https://github.com/apps/dependabot))
- feat\(engine\): batch EmbeddingHandler.embed\(\), fix\(binding-mcp\): tolerate a failing search backend [\#2512](https://github.com/aklivity/zilla/pull/2512) ([jfallows](https://github.com/jfallows))
- feat\(model-vector\): dedupe reject-phrase embedding across workers via a required store [\#2514](https://github.com/aklivity/zilla/pull/2514) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): avoid NPE on unrecognized JSON in tool call arguments [\#2515](https://github.com/aklivity/zilla/pull/2515) ([jfallows](https://github.com/jfallows))
- build: move NOTICE check to verify phase [\#2526](https://github.com/aklivity/zilla/pull/2526) ([jfallows](https://github.com/jfallows))
- ci: cache maven wrapper distribution to avoid per-build downloads [\#2527](https://github.com/aklivity/zilla/pull/2527) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): return HTTP 404 for unknown/expired MCP session [\#2528](https://github.com/aklivity/zilla/pull/2528) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): honor south exits' real capabilities in route resolution [\#2529](https://github.com/aklivity/zilla/pull/2529) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): bound will-message continuation read to the declared payload length [\#2534](https://github.com/aklivity/zilla/pull/2534) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-schema-registry\): support permanent delete for subject and schema version [\#2536](https://github.com/aklivity/zilla/pull/2536) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-http\): treat a genuinely empty tool-call response body as JSON null [\#2537](https://github.com/aklivity/zilla/pull/2537) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka-connect\): accept arbitrary connector config fields [\#2538](https://github.com/aklivity/zilla/pull/2538) ([jfallows](https://github.com/jfallows))
- fix\(examples\): cache npm install for mcp.proxy's "everything" service [\#2539](https://github.com/aklivity/zilla/pull/2539) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): stop reset\_offsets hanging after a stale stage END [\#2540](https://github.com/aklivity/zilla/pull/2540) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-http\): support ${result} in tool.summary [\#2541](https://github.com/aklivity/zilla/pull/2541) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-openapi\): advertise additionalProperties in generated tool input schema [\#2543](https://github.com/aklivity/zilla/pull/2543) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): reconnect KIND\_API\_REQUEST pool after idle teardown [\#2544](https://github.com/aklivity/zilla/pull/2544) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt\): stop reserving padding once the publish stream's window is exhausted [\#2545](https://github.com/aklivity/zilla/pull/2545) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): derive the merged produce window from the least budget offered [\#2546](https://github.com/aklivity/zilla/pull/2546) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): emit a window when a produce flush is acknowledged [\#2547](https://github.com/aklivity/zilla/pull/2547) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): account for the retained stream when granting the publish window [\#2548](https://github.com/aklivity/zilla/pull/2548) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): guard KafkaSignalStream flush against non-fetch merged kind [\#2549](https://github.com/aklivity/zilla/pull/2549) ([jfallows](https://github.com/jfallows))
- fix\(binding-mqtt-kafka\): guard doKafkaData against insufficient window budget [\#2550](https://github.com/aklivity/zilla/pull/2550) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): back off and reconnect proactively on NOT\_LEADER\_OR\_FOLLOWER [\#2555](https://github.com/aklivity/zilla/pull/2555) ([jfallows](https://github.com/jfallows))

## [2.3.0](https://github.com/aklivity/zilla/tree/2.3.0) (2026-08-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.2.3...2.3.0)

**Closed issues:**

- Extend vault SPI with KMS encryption operations [\#1678](https://github.com/aklivity/zilla/issues/1678) ([jfallows](https://github.com/jfallows))
- Add SecretKeyEntry encryption key support to filesystem vault [\#1679](https://github.com/aklivity/zilla/issues/1679) ([jfallows](https://github.com/jfallows))
- common-protobuf: support method- and field-level options overlay for FileDescriptorSet [\#2279](https://github.com/aklivity/zilla/issues/2279) ([jfallows](https://github.com/jfallows))
- Retain and expose schema field annotations from Avro, JSON Schema, and Protobuf codecs [\#2302](https://github.com/aklivity/zilla/issues/2302) ([jfallows](https://github.com/jfallows))
- engine: add per-message authorization to ModelPipeline.transform [\#2310](https://github.com/aklivity/zilla/issues/2310) ([jfallows](https://github.com/jfallows))
- Consolidate overlay: config across binding-openapi, binding-asyncapi, binding-openapi-asyncapi, binding-mcp-openapi; reposition as a peer of subject/version [\#2365](https://github.com/aklivity/zilla/issues/2365) ([jfallows](https://github.com/jfallows))
- Unused jakarta.json.bind module dependency in binding-openapi.conf/binding-asyncapi.conf/binding-openapi-asyncapi.conf [\#2372](https://github.com/aklivity/zilla/issues/2372) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(engine\): extend VaultHandler SPI with wrap/unwrap KMS operations [\#2367](https://github.com/aklivity/zilla/pull/2367) ([jfallows](https://github.com/jfallows))
- feat\(common-avro,common-json,common-protobuf\): retain and expose field-level schema annotations [\#2368](https://github.com/aklivity/zilla/pull/2368) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add per-message authorization to ModelPipeline.transform [\#2369](https://github.com/aklivity/zilla/pull/2369) ([jfallows](https://github.com/jfallows))
- feat\(config\): reposition overlay as peer of subject/version, share one implementation [\#2370](https://github.com/aklivity/zilla/pull/2370) ([jfallows](https://github.com/jfallows))
- feat\(vault-filesystem\): add SecretKeyEntry encryption key support [\#2371](https://github.com/aklivity/zilla/pull/2371) ([jfallows](https://github.com/jfallows))
- fix\(config\): remove unused jakarta.json.bind dependency from openapi/asyncapi bindings [\#2373](https://github.com/aklivity/zilla/pull/2373) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): support method- and field-level options overlay [\#2374](https://github.com/aklivity/zilla/pull/2374) ([jfallows](https://github.com/jfallows))

## [2.2.3](https://github.com/aklivity/zilla/tree/2.2.3) (2026-08-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.2.2...2.2.3)

**Closed issues:**

- engine: add Config/ConfigBuilder extension mechanism \(ConfigInfo, ConfigExtInfo, ConfigExtAdapter\) [\#2360](https://github.com/aklivity/zilla/issues/2360) ([jfallows](https://github.com/jfallows))
- engine: support x-incubating property-level schema annotation [\#2361](https://github.com/aklivity/zilla/issues/2361) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- engine: support x-incubating property-level schema annotation [\#2362](https://github.com/aklivity/zilla/pull/2362) ([jfallows](https://github.com/jfallows))
- engine: add Config/ConfigBuilder extension mechanism [\#2363](https://github.com/aklivity/zilla/pull/2363) ([jfallows](https://github.com/jfallows))

## [2.2.2](https://github.com/aklivity/zilla/tree/2.2.2) (2026-08-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.2.1...2.2.2)

**Merged pull requests:**

- fix\(binding-mcp\): fix DCR authorization-code elicitation flow for tools/call [\#2359](https://github.com/aklivity/zilla/pull/2359) ([jfallows](https://github.com/jfallows))

## [2.2.1](https://github.com/aklivity/zilla/tree/2.2.1) (2026-08-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.2.0...2.2.1)

**Merged pull requests:**

- fix\(binding-mcp\): preserve per-request elicitation timeout across proxy relay [\#2358](https://github.com/aklivity/zilla/pull/2358) ([jfallows](https://github.com/jfallows))

## [2.2.0](https://github.com/aklivity/zilla/tree/2.2.0) (2026-08-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.1.1...2.2.0)

**Closed issues:**

- Add a KafkaPipeline for message-level key/headers/value composition, retire KafkaExtractor's stash-and-replay [\#2329](https://github.com/aklivity/zilla/issues/2329) ([jfallows](https://github.com/jfallows))
- tls client binding: select client certificate from guarded session identity via routes\[\].with [\#2345](https://github.com/aklivity/zilla/issues/2345) ([jfallows](https://github.com/jfallows))
- Guard sessions acquired via reauthorize are never released except by binding-http [\#2355](https://github.com/aklivity/zilla/issues/2355) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-kafka\): add KafkaPipeline for message-level key/headers/value composition, retire KafkaExtractor's stash-and-replay [\#2331](https://github.com/aklivity/zilla/pull/2331) ([jfallows](https://github.com/jfallows))
- feat\(binding-tls\): select client certificate from guarded session identity [\#2347](https://github.com/aklivity/zilla/pull/2347) ([jfallows](https://github.com/jfallows))
- test\(model-protobuf\): add JMH benchmarks, fix allocations they found [\#2351](https://github.com/aklivity/zilla/pull/2351) ([jfallows](https://github.com/jfallows))
- test\(model-avro\): add JMH benchmarks for decode/encode pipeline [\#2352](https://github.com/aklivity/zilla/pull/2352) ([jfallows](https://github.com/jfallows))
- test\(model-json\): add JMH benchmarks, fix allocations they found [\#2353](https://github.com/aklivity/zilla/pull/2353) ([jfallows](https://github.com/jfallows))
- test\(engine\): let TestBindingFactory model guard session acquire+release [\#2356](https://github.com/aklivity/zilla/pull/2356) ([jfallows](https://github.com/jfallows))
- fix\(engine,binding-mqtt,binding-kafka,binding-mcp\): release guard sessions on connection end [\#2357](https://github.com/aklivity/zilla/pull/2357) ([jfallows](https://github.com/jfallows))

## [2.1.1](https://github.com/aklivity/zilla/tree/2.1.1) (2026-08-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.1.0...2.1.1)

**Closed issues:**

- binding-http: scope client connection capacity per origin, not per route [\#2339](https://github.com/aklivity/zilla/issues/2339) ([jfallows](https://github.com/jfallows))
- zpm install: module-generation phase logs nothing, making multi-minute stalls undiagnosable [\#2343](https://github.com/aklivity/zilla/issues/2343) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- fix\(binding-http\): scope client connection capacity per origin, not per route [\#2341](https://github.com/aklivity/zilla/pull/2341) ([jfallows](https://github.com/jfallows))
- test\(examples/mcp.proxy\): run the example verification inside the stack [\#2342](https://github.com/aklivity/zilla/pull/2342) ([jfallows](https://github.com/jfallows))
- fix\(examples/mcp.proxy\): remove unnecessary waits and bound the gates that remain [\#2344](https://github.com/aklivity/zilla/pull/2344) ([jfallows](https://github.com/jfallows))
- feat\(manager\): log phase and elapsed time during zpm install [\#2346](https://github.com/aklivity/zilla/pull/2346) ([jfallows](https://github.com/jfallows))
- fix\(manager\): bound the transfer timeouts when resolving dependencies [\#2348](https://github.com/aklivity/zilla/pull/2348) ([jfallows](https://github.com/jfallows))

## [2.1.0](https://github.com/aklivity/zilla/tree/2.1.0) (2026-08-08)

[Full Changelog](https://github.com/aklivity/zilla/compare/2.0.0...2.1.0)

**Closed issues:**

- release: create GitHub Release with version-specific CHANGELOG section, marked latest only when released from develop [\#2303](https://github.com/aklivity/zilla/issues/2303) ([jfallows](https://github.com/jfallows))
- Add a pluggable per-field ModelTransform hook to the model pipeline \(decode + encode\) [\#2325](https://github.com/aklivity/zilla/issues/2325) ([jfallows](https://github.com/jfallows))
- tls binding: supply verified peer certificate chain as guard credentials [\#2333](https://github.com/aklivity/zilla/issues/2333) ([jfallows](https://github.com/jfallows))
- x509 guard: authorize sessions from a verified client certificate chain [\#2334](https://github.com/aklivity/zilla/issues/2334) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(release\): create GitHub Release with version-specific changelog section [\#2304](https://github.com/aklivity/zilla/pull/2304) ([jfallows](https://github.com/jfallows))
- fix\(examples/mcp.proxy\): report failed assertions at the end of the log [\#2313](https://github.com/aklivity/zilla/pull/2313) ([jfallows](https://github.com/jfallows))
- Revise README for improved clarity and structure [\#2321](https://github.com/aklivity/zilla/pull/2321) ([llukyanov](https://github.com/llukyanov))
- fix\(binding-mcp\): acquire outbound guard credentials on the async path [\#2323](https://github.com/aklivity/zilla/pull/2323) ([jfallows](https://github.com/jfallows))
- feat\(engine\): guarantee async guard reauthorize completes strictly later [\#2324](https://github.com/aklivity/zilla/pull/2324) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add pluggable per-field ModelTransform hook to the model pipeline [\#2326](https://github.com/aklivity/zilla/pull/2326) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): guard flushNext against re-entrant drain [\#2327](https://github.com/aklivity/zilla/pull/2327) ([jfallows](https://github.com/jfallows))
- fix\(command-dump\): reassemble Kafka payloads split across DATA frames [\#2330](https://github.com/aklivity/zilla/pull/2330) ([ankitk-me](https://github.com/ankitk-me))
- fix\(binding-mcp\): surface an upstream non-2xx and keep an acquiring request alive [\#2332](https://github.com/aklivity/zilla/pull/2332) ([jfallows](https://github.com/jfallows))
- feat\(guard-x509\): authorize sessions from a verified client certificate chain [\#2335](https://github.com/aklivity/zilla/pull/2335) ([jfallows](https://github.com/jfallows))
- feat\(binding-tls\): supply verified peer certificate chain as guard credentials [\#2336](https://github.com/aklivity/zilla/pull/2336) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): answer 503, not 431, when the client pool is exhausted [\#2337](https://github.com/aklivity/zilla/pull/2337) ([jfallows](https://github.com/jfallows))

## [2.0.0](https://github.com/aklivity/zilla/tree/2.0.0) (2026-08-04)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.2.4...2.0.0)

**Implemented enhancements:**

- binding-mcp-schema-registry: implement mcp\_schema\_registry · proxy binding [\#1672](https://github.com/aklivity/zilla/issues/1672) ([jfallows](https://github.com/jfallows))
- binding-mcp-http: implement mcp\_http · proxy binding [\#1675](https://github.com/aklivity/zilla/issues/1675) ([jfallows](https://github.com/jfallows))
- Enable MemorySegment field accessors via DirectBufferEx buffer migration [\#1723](https://github.com/aklivity/zilla/issues/1723) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): add missing observability events for broker connectivity and protocol errors [\#1766](https://github.com/aklivity/zilla/issues/1766) ([ankitk-me](https://github.com/ankitk-me))
- common-json: composable streaming JSON pipeline SPI \(validate + project, payload path\) [\#1855](https://github.com/aklivity/zilla/issues/1855) ([jfallows](https://github.com/jfallows))
- model-avro: streaming converter on common-avro + common-json transcoder [\#1856](https://github.com/aklivity/zilla/issues/1856) ([jfallows](https://github.com/jfallows))
- model-protobuf: streaming converter on common-protobuf + common-json transcoder [\#1857](https://github.com/aklivity/zilla/issues/1857) ([jfallows](https://github.com/jfallows))
- Hoist OpenAPI model/view/parser APIs into a runtime/common-openapi module [\#1889](https://github.com/aklivity/zilla/issues/1889) ([jfallows](https://github.com/jfallows))
- Hoist AsyncAPI model/view/parser APIs into a runtime/common-asyncapi module [\#1890](https://github.com/aklivity/zilla/issues/1890) ([jfallows](https://github.com/jfallows))
- common-json: stream window-fragmented unconstrained values through the schema validator \(forward-and-suppress\) [\#1926](https://github.com/aklivity/zilla/issues/1926) ([jfallows](https://github.com/jfallows))
- common-json: stream object keys larger than the input window through the parser and all key-matching consumers [\#1954](https://github.com/aklivity/zilla/issues/1954) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): validate tools/call arguments at the proxy against cached tools/list inputSchema [\#1962](https://github.com/aklivity/zilla/issues/1962) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: produce + consume \(data plane\) [\#2117](https://github.com/aklivity/zilla/issues/2117) ([jfallows](https://github.com/jfallows))
- binding-kafka: add LIST\_GROUPS, DESCRIBE\_GROUPS, ALTER\_CONSUMER\_GROUP\_OFFSETS APIs [\#2119](https://github.com/aklivity/zilla/issues/2119) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: topic administration \(create\_topics, delete\_topics\) [\#2121](https://github.com/aklivity/zilla/issues/2121) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: cluster and broker overview \(list\_brokers, describe\_cluster\) [\#2122](https://github.com/aklivity/zilla/issues/2122) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: topic metadata \(list\_topics, describe\_topic, cluster\_overview\) [\#2124](https://github.com/aklivity/zilla/issues/2124) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: consumer group management \(list\_consumer\_groups, describe\_consumer\_group, reset\_offsets\) [\#2125](https://github.com/aklivity/zilla/issues/2125) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: configs \(describe\_configs, alter\_configs\) [\#2126](https://github.com/aklivity/zilla/issues/2126) ([jfallows](https://github.com/jfallows))
- binding-mcp: support resources/subscribe pass-through [\#2220](https://github.com/aklivity/zilla/issues/2220) ([jfallows](https://github.com/jfallows))
- binding-mcp-openapi / binding-mcp-http: derive and support tool annotations \(readOnlyHint, destructiveHint, idempotentHint, openWorldHint\) [\#2222](https://github.com/aklivity/zilla/issues/2222) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka / binding-mcp-schema-registry: add automated tool-schema consistency check \(annotations completeness + shared field naming\) [\#2249](https://github.com/aklivity/zilla/issues/2249) ([jfallows](https://github.com/jfallows))
- mcp bindings: unify route condition naming to singular tool/prompt/resource, with glob + array support where safe [\#2253](https://github.com/aklivity/zilla/issues/2253) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: add describe\_consumer\_group\_lag tool [\#2254](https://github.com/aklivity/zilla/issues/2254) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka / binding-mcp-schema-registry: add title annotation and real descriptions to every tool [\#2256](https://github.com/aklivity/zilla/issues/2256) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: reset\_offsets output doesn't echo partition/offset [\#2257](https://github.com/aklivity/zilla/issues/2257) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: split describe\_configs/alter\_configs into describe\_topic\_configs/describe\_broker\_configs and alter\_topic\_configs/alter\_broker\_configs [\#2258](https://github.com/aklivity/zilla/issues/2258) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: add list\_acls, create\_acls, delete\_acls tools [\#2259](https://github.com/aklivity/zilla/issues/2259) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka-connect: new binding exposing Kafka Connect REST API as MCP tools [\#2261](https://github.com/aklivity/zilla/issues/2261) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: rename produce to produce\_message, add headers input, add structured output [\#2281](https://github.com/aklivity/zilla/issues/2281) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: rename consume to consume\_messages, declare output schema with partition/offset/timestamp and collision-splitting headers [\#2282](https://github.com/aklivity/zilla/issues/2282) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Invalid arguments to zilla\_\_execute\_tool cause hang/timeout instead of rejection [\#2216](https://github.com/aklivity/zilla/issues/2216) ([ankitk-me](https://github.com/ankitk-me))
- `kafka__consume`: omitting limit increases response time [\#2217](https://github.com/aklivity/zilla/issues/2217) ([ankitk-me](https://github.com/ankitk-me))
- binding-mcp-kafka: delete\_topics, alter\_configs, reset\_offsets have missing/incorrect tool annotations [\#2247](https://github.com/aklivity/zilla/issues/2247) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: reset\_offsets uses `group` where describe\_consumer\_group uses `group_id` [\#2248](https://github.com/aklivity/zilla/issues/2248) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Support `tls` deferring to vault for list of keys or trusted certificates, support `filesystem` vault [\#1576](https://github.com/aklivity/zilla/issues/1576) ([jfallows](https://github.com/jfallows))
- binding-mcp-openapi: implement mcp\_openapi · proxy binding [\#1673](https://github.com/aklivity/zilla/issues/1673) ([jfallows](https://github.com/jfallows))
- Support routing based on TLS client certificate presence/signer for mixed-auth endpoints on shared port [\#1697](https://github.com/aklivity/zilla/issues/1697) ([akrambek](https://github.com/akrambek))
- binding-mcp: add cache option to mcp · proxy binding [\#1737](https://github.com/aklivity/zilla/issues/1737) ([jfallows](https://github.com/jfallows))
- binding-mcp server: emit Alt-Svc header advertising engine service hostname [\#1770](https://github.com/aklivity/zilla/issues/1770) ([jfallows](https://github.com/jfallows))
- binding-http: translate Alt-Svc placeholder to wire-level ALPN, host, and physical port [\#1772](https://github.com/aklivity/zilla/issues/1772) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): notification-driven cache refresh via list\_changed [\#1776](https://github.com/aklivity/zilla/issues/1776) ([jfallows](https://github.com/jfallows))
- binding-mcp: add missing peer-to-peer ApplicationIT coverage for 14 scenarios [\#1783](https://github.com/aklivity/zilla/issues/1783) ([jfallows](https://github.com/jfallows))
- binding-mcp: propagate upstream auth challenges to inbound client [\#1795](https://github.com/aklivity/zilla/issues/1795) ([jfallows](https://github.com/jfallows))
- Deprecate Kafka-group session ownership in mqtt-kafka binding [\#1797](https://github.com/aklivity/zilla/issues/1797) ([jfallows](https://github.com/jfallows))
- Migrate mqtt-kafka session ownership to Store SPI [\#1798](https://github.com/aklivity/zilla/issues/1798) ([jfallows](https://github.com/jfallows))
- Move MQTT QoS state into mqtt-sessions topic and consolidate session keys [\#1799](https://github.com/aklivity/zilla/issues/1799) ([jfallows](https://github.com/jfallows))
- Move replica identity from per-binding serverRef to engine-level service config [\#1800](https://github.com/aklivity/zilla/issues/1800) ([jfallows](https://github.com/jfallows))
- Split `Engine.start()` into `init()` + `start()` with optional `beforeStart` hook [\#1807](https://github.com/aklivity/zilla/issues/1807) ([jfallows](https://github.com/jfallows))
- binding-mcp: per-toolkit elicitation for `mcp` proxy [\#1810](https://github.com/aklivity/zilla/issues/1810) ([jfallows](https://github.com/jfallows))
- binding-http: client connection reuse per origin/authority + per-connection exchange/queue scope [\#1811](https://github.com/aklivity/zilla/issues/1811) ([jfallows](https://github.com/jfallows))
- binding-mcp: deterministic cache refresh startup/teardown + coalesced re-arming [\#1813](https://github.com/aklivity/zilla/issues/1813) ([jfallows](https://github.com/jfallows))
- binding-mcp: single session-id contract, negotiated protocol-version, partial-success hydration [\#1815](https://github.com/aklivity/zilla/issues/1815) ([jfallows](https://github.com/jfallows))
- binding-mcp: proxy hydration/forwarding fixes + per-upstream bootstrap credential [\#1817](https://github.com/aklivity/zilla/issues/1817) ([jfallows](https://github.com/jfallows))
- binding-mcp: offer MCP 2025-11-25 + negotiate elicitation.url capability to enable url-mode elicitation [\#1819](https://github.com/aklivity/zilla/issues/1819) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): support guard injection for kafka client credentials [\#1824](https://github.com/aklivity/zilla/issues/1824) ([ankitk-me](https://github.com/ankitk-me))
- metrics-mcp: instrument all MCP methods `initialize`, `tools/*`, `resources/*`, `prompts/*` [\#1825](https://github.com/aklivity/zilla/issues/1825) ([jfallows](https://github.com/jfallows))
- binding-mcp: per-client `tools/list` filtering by per-tool authorization metadata [\#1831](https://github.com/aklivity/zilla/issues/1831) ([jfallows](https://github.com/jfallows))
- binding-mcp: per-route primitive-name allow-set filtering for mcp proxy [\#1833](https://github.com/aklivity/zilla/issues/1833) ([jfallows](https://github.com/jfallows))
- model-json: streaming projecting + validating JSON converter \(on common-json\) [\#1835](https://github.com/aklivity/zilla/issues/1835) ([jfallows](https://github.com/jfallows))
- engine: unify model ConverterHandler and ValidatorHandler into a single streaming model handler [\#1836](https://github.com/aklivity/zilla/issues/1836) ([jfallows](https://github.com/jfallows))
- common-avro: streaming Avro decode/encode + schema validation, with JSON transcoding via common-json [\#1838](https://github.com/aklivity/zilla/issues/1838) ([jfallows](https://github.com/jfallows))
- common-protobuf: streaming Protobuf decode/encode + descriptor validation, with JSON transcoding via common-json [\#1839](https://github.com/aklivity/zilla/issues/1839) ([jfallows](https://github.com/jfallows))
- common-yaml: self-contained streaming YAML parse + generate \(peer to common-json\) [\#1843](https://github.com/aklivity/zilla/issues/1843) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka\): support SASL/OAUTHBEARER mechanism for Kafka client [\#1868](https://github.com/aklivity/zilla/issues/1868) ([ankitk-me](https://github.com/ankitk-me))
- common-json: streaming JSON-in-JSON escaping \(generator escape mode + consumption-driven segment writing\) [\#1878](https://github.com/aklivity/zilla/issues/1878) ([jfallows](https://github.com/jfallows))
- common-json: unify scalar value delivery — tighten getSegment contract, fold DECODED into STRUCTURED, propagate flow control to the parser [\#1887](https://github.com/aklivity/zilla/issues/1887) ([jfallows](https://github.com/jfallows))
- common-yaml: incremental, buffer-backed YAML parser to remove eager-parse allocation [\#1905](https://github.com/aklivity/zilla/issues/1905) ([jfallows](https://github.com/jfallows))
- Unify model validation-failure diagnostics behind a common-\* reporter SPI [\#1914](https://github.com/aklivity/zilla/issues/1914) ([jfallows](https://github.com/jfallows))
- Surface verbatim schema-validation diagnostics through the streaming JSON pipeline \(validator-throws + line/column tracking\) [\#1919](https://github.com/aklivity/zilla/issues/1919) ([jfallows](https://github.com/jfallows))
- common-json: trie-based pointer matching in JsonProjectorImpl to drop key-name buffering [\#1930](https://github.com/aklivity/zilla/issues/1930) ([jfallows](https://github.com/jfallows))
- common-json: JSON Schema `pattern` compiled with Java Pattern rejects valid ECMA-262 regexes [\#1935](https://github.com/aklivity/zilla/issues/1935) ([jfallows](https://github.com/jfallows))
- engine: add identity\(\) capability to ModelPipeline so callers can skip buffer-and-hold for validators [\#1956](https://github.com/aklivity/zilla/issues/1956) ([jfallows](https://github.com/jfallows))
- Remove Jackson dependency from binding-asyncapi [\#1967](https://github.com/aklivity/zilla/issues/1967) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): agent-callable tool search in mcp proxy with BM25 ranking [\#1969](https://github.com/aklivity/zilla/issues/1969) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): configurable eager tool set under cache.tools.eager [\#1970](https://github.com/aklivity/zilla/issues/1970) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mcp-http\): split the general-purpose proxy stream into per-request-kind stream classes [\#1976](https://github.com/aklivity/zilla/issues/1976) ([jfallows](https://github.com/jfallows))
- common-yaml: YamlJsonParser.getObject\(\)/getValue\(\) corrupt parser position from a JSON-B custom deserializer or adapter [\#1997](https://github.com/aklivity/zilla/issues/1997) ([jfallows](https://github.com/jfallows))
- common-json/common-agrona: relocate DirectBufferInputStreamEx to common-agrona; clean up JsonNode's dependency on it [\#1999](https://github.com/aklivity/zilla/issues/1999) ([jfallows](https://github.com/jfallows))
- common-asyncapi: adopt generic extension/binding access instead of hardcoded consumer types [\#2002](https://github.com/aklivity/zilla/issues/2002) ([jfallows](https://github.com/jfallows))
- common-openapi: model oauth2 securityScheme flows as typed OpenapiOAuthFlow\(s\) instead of raw Object [\#2003](https://github.com/aklivity/zilla/issues/2003) ([jfallows](https://github.com/jfallows))
- common-openapi: support prefix-wildcard extension registration \(withExtension\("x-google-\*", type\)\) [\#2006](https://github.com/aklivity/zilla/issues/2006) ([jfallows](https://github.com/jfallows))
- common-openapi: scope extension registration by OpenAPI object kind, not name alone [\#2008](https://github.com/aklivity/zilla/issues/2008) ([jfallows](https://github.com/jfallows))
- common-asyncapi: introduce AsyncapiExtension for generic x-\* vendor extensions, mirroring OpenapiExtension [\#2011](https://github.com/aklivity/zilla/issues/2011) ([jfallows](https://github.com/jfallows))
- UnsafeBufferEx.asNative\(\) drops wrapAdjustment when wrapping a sub-range of a direct ByteBuffer [\#2014](https://github.com/aklivity/zilla/issues/2014) ([jfallows](https://github.com/jfallows))
- common-json: JsonSchema validator stalls forever \(never REJECTED\) on a scalar value larger than the fed window [\#2016](https://github.com/aklivity/zilla/issues/2016) ([jfallows](https://github.com/jfallows))
- common-json: JsonGeneratorEx's convenience write API has no real bounds check against its wrap\(\) limit [\#2017](https://github.com/aklivity/zilla/issues/2017) ([jfallows](https://github.com/jfallows))
- mcp\_http: remove static prompts support [\#2018](https://github.com/aklivity/zilla/issues/2018) ([jfallows](https://github.com/jfallows))
- common-openapi: resolve full servers\[\] precedence \(operation > path-item > root\) in OpenapiOperationView [\#2020](https://github.com/aklivity/zilla/issues/2020) ([jfallows](https://github.com/jfallows))
- mcp\_openapi: bulk/tag/pattern route selection, when.capability, deterministic tool naming [\#2021](https://github.com/aklivity/zilla/issues/2021) ([jfallows](https://github.com/jfallows))
- mcp\_openapi: params: rebinding and authored tool input schemas [\#2022](https://github.com/aklivity/zilla/issues/2022) ([jfallows](https://github.com/jfallows))
- mcp\_openapi: options.resources overrides, resource/template discrimination, query param omit-when-absent [\#2023](https://github.com/aklivity/zilla/issues/2023) ([jfallows](https://github.com/jfallows))
- engine: add Binding.validate\(BindingConfig\) SPI hook for cross-field config validation at load time [\#2031](https://github.com/aklivity/zilla/issues/2031) ([jfallows](https://github.com/jfallows))
- binding-mcp: support resources/templates/list as a distinct JSON-RPC method \(server, proxy, client kinds\) [\#2033](https://github.com/aklivity/zilla/issues/2033) ([jfallows](https://github.com/jfallows))
- common-json/common-avro/common-protobuf: JsonGeneratorImpl's atomic write methods have no room check [\#2040](https://github.com/aklivity/zilla/issues/2040) ([jfallows](https://github.com/jfallows))
- common-json: JsonGeneratorImpl's GENERATE\_ESCAPED mode under-reserves room, overrunning the wrapped buffer [\#2043](https://github.com/aklivity/zilla/issues/2043) ([jfallows](https://github.com/jfallows))
- binding-mcp: client kind lacks per-tool scope guarding \(when/guarded + securitySchemes injection\) [\#2046](https://github.com/aklivity/zilla/issues/2046) ([jfallows](https://github.com/jfallows))
- mcp\_proxy tools/list omits mcp\_http/mcp\_openapi toolkits under any scoped token [\#2058](https://github.com/aklivity/zilla/issues/2058) ([jfallows](https://github.com/jfallows))
- mcp\_openapi/mcp\_http tool calls with a JSON body fail: call arguments not forwarded to the backend request body [\#2059](https://github.com/aklivity/zilla/issues/2059) ([jfallows](https://github.com/jfallows))
- mcp url-mode elicitation: tool call never resumes/returns its result after elicitation completes [\#2060](https://github.com/aklivity/zilla/issues/2060) ([jfallows](https://github.com/jfallows))
- mcp proxy: routes\[\].with.cache.credentials should fall back to options.cache.authorization's credential [\#2062](https://github.com/aklivity/zilla/issues/2062) ([jfallows](https://github.com/jfallows))
- mcp proxy: toolkit-level guarded routes don't propagate scope into cached tools/list, leaking to unauthenticated callers [\#2063](https://github.com/aklivity/zilla/issues/2063) ([jfallows](https://github.com/jfallows))
- Align route when/with naming \(api-id/operation-id → spec/operation\) and add tag/glob bulk selection across openapi, openapi-asyncapi, asyncapi [\#2067](https://github.com/aklivity/zilla/issues/2067) ([jfallows](https://github.com/jfallows))
- Split servers \(path routing\) from server \(deployment target\) on openapi/asyncapi client/server kinds [\#2069](https://github.com/aklivity/zilla/issues/2069) ([jfallows](https://github.com/jfallows))
- binding-mcp: add telemetry events for session lifecycle, bearer auth rejection, and elicitation timeout [\#2070](https://github.com/aklivity/zilla/issues/2070) ([jfallows](https://github.com/jfallows))
- mcp: split search-active tool catalog into search\_tools / describe\_tool / execute\_tool [\#2081](https://github.com/aklivity/zilla/issues/2081) ([jfallows](https://github.com/jfallows))
- binding-mcp-openapi: support operator-declared guarded routes independent of OpenAPI security schemes [\#2103](https://github.com/aklivity/zilla/issues/2103) ([jfallows](https://github.com/jfallows))
- binding-mcp-schema-registry: add kind: proxy variant with operator-declared exit [\#2104](https://github.com/aklivity/zilla/issues/2104) ([jfallows](https://github.com/jfallows))
- Follow-up: consolidate remaining options.\* abstraction leaks in openapi/asyncapi [\#2113](https://github.com/aklivity/zilla/issues/2113) ([jfallows](https://github.com/jfallows))
- binding-kafka: cache-client fetch never recovers if the one-shot startup bootstrap fails [\#2116](https://github.com/aklivity/zilla/issues/2116) ([jfallows](https://github.com/jfallows))
- Overlay mechanism for openapi/asyncapi specs: OpenAPI Overlay Specification + shared JSONPath in common-json [\#2127](https://github.com/aklivity/zilla/issues/2127) ([jfallows](https://github.com/jfallows))
- Add a `zilla logs` command to tail engine events, for use as a reliable readiness/health check [\#2131](https://github.com/aklivity/zilla/issues/2131) ([jfallows](https://github.com/jfallows))
- binding-http client kind: support outbound credential injection via options.authorization [\#2132](https://github.com/aklivity/zilla/issues/2132) ([jfallows](https://github.com/jfallows))
- binding-openapi-asyncapi: options.specs.asyncapi.<name>.security is accepted but never consumed [\#2133](https://github.com/aklivity/zilla/issues/2133) ([jfallows](https://github.com/jfallows))
- Readonly Engine attach zeroes live events ring buffer and corrupts Info reads [\#2137](https://github.com/aklivity/zilla/issues/2137) ([jfallows](https://github.com/jfallows))
- Readonly Engine close writes spurious engine.stopped event to live engine's event ring buffer [\#2140](https://github.com/aklivity/zilla/issues/2140) ([jfallows](https://github.com/jfallows))
- Readonly Engine attach \(zilla logs/metrics\) resets the live tuning file, crashing the running engine [\#2143](https://github.com/aklivity/zilla/issues/2143) ([jfallows](https://github.com/jfallows))
- Canonicalize/un-canonicalize request path and location values at the server/client stream-factory boundary [\#2145](https://github.com/aklivity/zilla/issues/2145) ([jfallows](https://github.com/jfallows))
- binding-asyncapi: AsyncAPI 3.0 channel-level `servers` scoping is not parsed [\#2150](https://github.com/aklivity/zilla/issues/2150) ([jfallows](https://github.com/jfallows))
- Put /opt/zilla on PATH in the Docker image so `zilla` works as a bare command [\#2153](https://github.com/aklivity/zilla/issues/2153) ([jfallows](https://github.com/jfallows))
- binding-tls: mutual/trustcacerts defaults computed in two places, wrong for no-refs vault case [\#2157](https://github.com/aklivity/zilla/issues/2157) ([jfallows](https://github.com/jfallows))
- guard-identity: rename to guard-inline, add Guard.aliases\(\) for backwards-compatible identity alias [\#2182](https://github.com/aklivity/zilla/issues/2182) ([jfallows](https://github.com/jfallows))
- binding-kafka: remove per-topic route matching \(`when: topic`\) from the `client` kind [\#2199](https://github.com/aklivity/zilla/issues/2199) ([jfallows](https://github.com/jfallows))
- guard-inline: support format-based splitting of identity and credentials from a compound session value [\#2201](https://github.com/aklivity/zilla/issues/2201) ([jfallows](https://github.com/jfallows))
- Split binding / guard / vault / catalog / exporter / model / store config into standalone config/\*.conf modules [\#2203](https://github.com/aklivity/zilla/issues/2203) ([jfallows](https://github.com/jfallows))
- binding-mcp-openapi: add kind: proxy variant with operator-declared exit [\#2237](https://github.com/aklivity/zilla/issues/2237) ([jfallows](https://github.com/jfallows))
- binding-mcp-http: add kind: client \(implicit sys:http\_client exit\) and require exit for kind: proxy [\#2238](https://github.com/aklivity/zilla/issues/2238) ([jfallows](https://github.com/jfallows))
- binding-tcp: kind: server's per-route exit requirement doesn't actually enforce anything [\#2239](https://github.com/aklivity/zilla/issues/2239) ([jfallows](https://github.com/jfallows))
- mcp proxy: disambiguate tool `title` across toolkits [\#2260](https://github.com/aklivity/zilla/issues/2260) ([jfallows](https://github.com/jfallows))
- binding-mcp-http/mcp-openapi: tool title nested in annotations, but McpToolTitleDisambiguator reads it top-level [\#2270](https://github.com/aklivity/zilla/issues/2270) ([jfallows](https://github.com/jfallows))
- mcp-kafka-connect toolkit never hydrates behind mcp\(proxy\) against a real Kafka Connect worker [\#2273](https://github.com/aklivity/zilla/issues/2273) ([jfallows](https://github.com/jfallows))
- mcp-kafka: normalize inconsistent field naming across tool schemas \(topic/name, partition/partition\_id, additionalProperties\) [\#2284](https://github.com/aklivity/zilla/issues/2284) ([jfallows](https://github.com/jfallows))
- mcp-kafka: tool schema completeness gaps \(create\_topics sub-schemas, timeout availability\) [\#2285](https://github.com/aklivity/zilla/issues/2285) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- build\(deps\): bump docker/login-action from 3 to 4 [\#1645](https://github.com/aklivity/zilla/pull/1645) ([dependabot[bot]](https://github.com/apps/dependabot))
- feat\(binding-mcp-kafka\): implement mcp\_kafka proxy binding [\#1714](https://github.com/aklivity/zilla/pull/1714) ([jfallows](https://github.com/jfallows))
- feat\(engine\): migrate Agrona buffer types to UnsafeBufferEx extension library [\#1733](https://github.com/aklivity/zilla/pull/1733) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): export telemetry events [\#1768](https://github.com/aklivity/zilla/pull/1768) ([ankitk-me](https://github.com/ankitk-me))
- Support routing based on TLS client certificate presence/signer for mixed-auth endpoints on shared port [\#1769](https://github.com/aklivity/zilla/pull/1769) ([akrambek](https://github.com/akrambek))
- feat\(binding-mcp\): emit Alt-Svc response header from server [\#1773](https://github.com/aklivity/zilla/pull/1773) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): mcp · proxy cache option \(\#1737\) [\#1774](https://github.com/aklivity/zilla/pull/1774) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): translate Alt-Svc http= placeholder to ALPN id [\#1775](https://github.com/aklivity/zilla/pull/1775) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump docker/build-push-action from 6 to 7 [\#1777](https://github.com/aklivity/zilla/pull/1777) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): Bump azure/setup-helm from 4 to 5 [\#1778](https://github.com/aklivity/zilla/pull/1778) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump ubuntu from jammy-20260410 to jammy-20260509 in /cloud/docker-image/src/main/docker [\#1779](https://github.com/aklivity/zilla/pull/1779) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump org.testcontainers:testcontainers-bom from 2.0.2 to 2.0.5 [\#1780](https://github.com/aklivity/zilla/pull/1780) ([dependabot[bot]](https://github.com/apps/dependabot))
- Add MCP lifecycle and toolkit integration tests [\#1784](https://github.com/aklivity/zilla/pull/1784) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): immediate retry metadata refresh [\#1786](https://github.com/aklivity/zilla/pull/1786) ([ankitk-me](https://github.com/ankitk-me))
- Add support for MCP list changed notifications [\#1789](https://github.com/aklivity/zilla/pull/1789) ([jfallows](https://github.com/jfallows))
- Add lock, unlock, and watch operations to StoreHandler [\#1790](https://github.com/aklivity/zilla/pull/1790) ([jfallows](https://github.com/jfallows))
- Support aggregate event IDs for multi-toolkit MCP proxy [\#1791](https://github.com/aklivity/zilla/pull/1791) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add renew operation to StoreHandler [\#1792](https://github.com/aklivity/zilla/pull/1792) ([jfallows](https://github.com/jfallows))
- feat\(guard-identity\): add identity guard for unvalidated bearer pass-through [\#1794](https://github.com/aklivity/zilla/pull/1794) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): propagate upstream Bearer auth challenges and defer per-request app stream end [\#1796](https://github.com/aklivity/zilla/pull/1796) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt-kafka\): deprecate Kafka-group session ownership \(\#1797\) [\#1802](https://github.com/aklivity/zilla/pull/1802) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mqtt\): move session-ownership store option and warning from mqtt-kafka [\#1804](https://github.com/aklivity/zilla/pull/1804) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mqtt\): remove session-ownership store option and warning [\#1805](https://github.com/aklivity/zilla/pull/1805) ([jfallows](https://github.com/jfallows))
- \[2.0\] Refactor MQTT session management to use store-based persistence [\#1806](https://github.com/aklivity/zilla/pull/1806) ([jfallows](https://github.com/jfallows))
- Separate engine initialization from startup [\#1808](https://github.com/aklivity/zilla/pull/1808) ([jfallows](https://github.com/jfallows))
- fix\(engine\): release worker buffers in coordinated close to avoid JVM crash on binding fault [\#1809](https://github.com/aklivity/zilla/pull/1809) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): client connection reuse per origin/authority + per-connection exchange/queue scope [\#1812](https://github.com/aklivity/zilla/pull/1812) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): deterministic cache refresh startup/teardown + coalesced re-arming [\#1814](https://github.com/aklivity/zilla/pull/1814) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): single session-id contract, negotiated protocol-version, partial-success hydration [\#1816](https://github.com/aklivity/zilla/pull/1816) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): proxy hydration/forwarding fixes + per-upstream bootstrap credential [\#1818](https://github.com/aklivity/zilla/pull/1818) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): offer 2025-11-25 and negotiate elicitation url capability [\#1820](https://github.com/aklivity/zilla/pull/1820) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): parse initialize without JPMS-blocked reflection [\#1821](https://github.com/aklivity/zilla/pull/1821) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): decode JSON-RPC requests independent of field order [\#1822](https://github.com/aklivity/zilla/pull/1822) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): keep proxied tool-call result when upstream sends a resumable flush [\#1823](https://github.com/aklivity/zilla/pull/1823) ([jfallows](https://github.com/jfallows))
- feat\(command-dump\): pluggable Wireshark dissector via ZillaDumpDissectorSpi [\#1830](https://github.com/aklivity/zilla/pull/1830) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-http\): mcp\_http · proxy binding [\#1832](https://github.com/aklivity/zilla/pull/1832) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): per-toolkit elicitation for the mcp proxy \(\#1810\) [\#1834](https://github.com/aklivity/zilla/pull/1834) ([jfallows](https://github.com/jfallows))
- Add MCP metrics support with counters and histograms [\#1837](https://github.com/aklivity/zilla/pull/1837) ([jfallows](https://github.com/jfallows))
- fix\(docker-image\): include metrics-mcp module in the runtime image [\#1840](https://github.com/aklivity/zilla/pull/1840) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): per-route allow-set filtering for tools/prompts/resources \(\#1833\) [\#1841](https://github.com/aklivity/zilla/pull/1841) ([jfallows](https://github.com/jfallows))
- Add test for elicitation challenge after tool result [\#1842](https://github.com/aklivity/zilla/pull/1842) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): defer reply content-type for elicitation-capable sessions [\#1844](https://github.com/aklivity/zilla/pull/1844) ([jfallows](https://github.com/jfallows))
- feat\(common-yaml\): self-contained streaming YAML parse + generate [\#1845](https://github.com/aklivity/zilla/pull/1845) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): composable streaming JSON pipeline SPI \(validate + project\) [\#1846](https://github.com/aklivity/zilla/pull/1846) ([jfallows](https://github.com/jfallows))
- \[codex\] Raise metrics-grpc coverage gate [\#1847](https://github.com/aklivity/zilla/pull/1847) ([jfallows](https://github.com/jfallows))
- \[codex\] Improve binding-mcp coverage gate [\#1848](https://github.com/aklivity/zilla/pull/1848) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): reset streaming response on remote client disconnect [\#1850](https://github.com/aklivity/zilla/pull/1850) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): SEP-1036 url-mode elicitation \(passthrough + broker\) [\#1851](https://github.com/aklivity/zilla/pull/1851) ([jfallows](https://github.com/jfallows))
- feat\(examples\): mcp.proxy demonstrates url-mode elicitation aggregation [\#1852](https://github.com/aklivity/zilla/pull/1852) ([jfallows](https://github.com/jfallows))
- Refactor MCP client/server configuration and remove route-based headers [\#1853](https://github.com/aklivity/zilla/pull/1853) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): JSON Schema validator with diagnostics and multi-draft parity [\#1859](https://github.com/aklivity/zilla/pull/1859) ([jfallows](https://github.com/jfallows))
- support guard injection for kafka client credentials [\#1860](https://github.com/aklivity/zilla/pull/1860) ([ankitk-me](https://github.com/ankitk-me))
- Add streaming JSON schema validation via ValidatingParser [\#1861](https://github.com/aklivity/zilla/pull/1861) ([jfallows](https://github.com/jfallows))
- Rename watch test barriers for clarity [\#1862](https://github.com/aklivity/zilla/pull/1862) ([jfallows](https://github.com/jfallows))
- Add local test runner script for examples [\#1863](https://github.com/aklivity/zilla/pull/1863) ([jfallows](https://github.com/jfallows))
- chore\(docker-image\): drop stale leadpony justify/joy assembly includes [\#1864](https://github.com/aklivity/zilla/pull/1864) ([jfallows](https://github.com/jfallows))
- Add Jakarta JSON-P provider implementation [\#1869](https://github.com/aklivity/zilla/pull/1869) ([jfallows](https://github.com/jfallows))
- Add segmented delivery mode to JSON streaming pipeline [\#1870](https://github.com/aklivity/zilla/pull/1870) ([jfallows](https://github.com/jfallows))
- Add common-protobuf: descriptor-driven Protobuf wire codec [\#1871](https://github.com/aklivity/zilla/pull/1871) ([jfallows](https://github.com/jfallows))
- Add common-avro module for streaming Avro codec [\#1872](https://github.com/aklivity/zilla/pull/1872) ([jfallows](https://github.com/jfallows))
- Add streaming JSON pipeline to common-json: bounded back-pressure, verbatim values, zero-allocation projection [\#1873](https://github.com/aklivity/zilla/pull/1873) ([jfallows](https://github.com/jfallows))
- Add Docker Hub authentication and ZPM cache to CI workflows [\#1874](https://github.com/aklivity/zilla/pull/1874) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): validate tools/call arguments at the proxy [\#1877](https://github.com/aklivity/zilla/pull/1877) ([jfallows](https://github.com/jfallows))
- Add escape mode to JSON generator for JSON-in-JSON encoding [\#1879](https://github.com/aklivity/zilla/pull/1879) ([jfallows](https://github.com/jfallows))
- Support fragmented JSON values across input windows [\#1880](https://github.com/aklivity/zilla/pull/1880) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): project kept scalar leaves fragmented across input windows [\#1881](https://github.com/aklivity/zilla/pull/1881) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): stream kept scalar leaves via append-only consumed pushback [\#1882](https://github.com/aklivity/zilla/pull/1882) ([jfallows](https://github.com/jfallows))
- Add network-level MCP elicitation callback test with context [\#1883](https://github.com/aklivity/zilla/pull/1883) ([jfallows](https://github.com/jfallows))
- feat\(common-avro\): add JSON ↔ Avro streaming bridge [\#1884](https://github.com/aklivity/zilla/pull/1884) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): expose JsonParserEx.reset\(\) [\#1885](https://github.com/aklivity/zilla/pull/1885) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): protobuf↔JSON bridge via ProtobufJson [\#1886](https://github.com/aklivity/zilla/pull/1886) ([jfallows](https://github.com/jfallows))
- common-json: converge scalar value delivery — canonical structured rendering, unified consumed\(\) flow control, remove Delivery.DECODED [\#1888](https://github.com/aklivity/zilla/pull/1888) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-openapi\): implement mcp\_openapi proxy binding [\#1891](https://github.com/aklivity/zilla/pull/1891) ([jfallows](https://github.com/jfallows))
- refactor\(common-json\): consolidate scalar and key reads on getStringView [\#1892](https://github.com/aklivity/zilla/pull/1892) ([jfallows](https://github.com/jfallows))
- refactor\(common-avro\): make AvroSink stateless \(resume event + consumed\(\) pushback\) [\#1893](https://github.com/aklivity/zilla/pull/1893) ([jfallows](https://github.com/jfallows))
- perf\(common-yaml\): stream generator output and reduce parse allocations [\#1894](https://github.com/aklivity/zilla/pull/1894) ([jfallows](https://github.com/jfallows))
- refactor\(common-protobuf\): stateless wire sinks \(pump-owned resume cursor + consumed\(\) pushback\) [\#1895](https://github.com/aklivity/zilla/pull/1895) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-http\): align JSON key reads with getStringView\(\) [\#1896](https://github.com/aklivity/zilla/pull/1896) ([jfallows](https://github.com/jfallows))
- support `oauthbearer` `sasl` mechanism in kafka binding & support `identity` `guard` options with static identity and credentials [\#1898](https://github.com/aklivity/zilla/pull/1898) ([ankitk-me](https://github.com/ankitk-me))
- build\(deps\): Bump alpine from 3.23.4 to 3.24.1 in /cloud/docker-image/src/main/docker [\#1899](https://github.com/aklivity/zilla/pull/1899) ([dependabot[bot]](https://github.com/apps/dependabot))
- ci: cache and authenticate Docker Hub image pulls to survive rate limits [\#1901](https://github.com/aklivity/zilla/pull/1901) ([jfallows](https://github.com/jfallows))
- Parameterize ZpmInstallTest with dynamic version properties [\#1902](https://github.com/aklivity/zilla/pull/1902) ([jfallows](https://github.com/jfallows))
- build\(deps\): bump hono from 4.12.23 to 4.12.26 in /examples/mcp.proxy/url-elicit [\#1903](https://github.com/aklivity/zilla/pull/1903) ([dependabot[bot]](https://github.com/apps/dependabot))
- perf\(common-json\): cut hot-path allocations in JSON DOM and schema validation [\#1904](https://github.com/aklivity/zilla/pull/1904) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): compile ProtobufSchema from .proto source text [\#1906](https://github.com/aklivity/zilla/pull/1906) ([jfallows](https://github.com/jfallows))
- feat\(model-json\): streaming projecting + validating JSON converter [\#1907](https://github.com/aklivity/zilla/pull/1907) ([jfallows](https://github.com/jfallows))
- refactor\(common-json\): adapt JsonParserEx via Source/Control instead of casting [\#1908](https://github.com/aklivity/zilla/pull/1908) ([jfallows](https://github.com/jfallows))
- feat\(model-avro\): re-platform converter and validator onto common-avro + common-json [\#1909](https://github.com/aklivity/zilla/pull/1909) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): message-index resolution + JsonFormat-compatible JSON options [\#1910](https://github.com/aklivity/zilla/pull/1910) ([jfallows](https://github.com/jfallows))
- Parse YAML through a single-pass streaming scanner and retire the eager parser [\#1911](https://github.com/aklivity/zilla/pull/1911) ([jfallows](https://github.com/jfallows))
- feat\(model-protobuf\): re-platform converter onto common-protobuf, drop protobuf-java [\#1912](https://github.com/aklivity/zilla/pull/1912) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): strict reject-unknown-fields option + pipeline rejection reason [\#1913](https://github.com/aklivity/zilla/pull/1913) ([jfallows](https://github.com/jfallows))
- support `kind` in `guard` [\#1915](https://github.com/aklivity/zilla/pull/1915) ([ankitk-me](https://github.com/ankitk-me))
- Refactor common-json/avro/protobuf streaming window API: remaining\(\) and \(offset, limit\) [\#1916](https://github.com/aklivity/zilla/pull/1916) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): stream large scalar values through bounded windows \(ProtobufJson generator + parser\) [\#1917](https://github.com/aklivity/zilla/pull/1917) ([jfallows](https://github.com/jfallows))
- Add diagnostic reporting for pipeline rejections [\#1918](https://github.com/aklivity/zilla/pull/1918) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): surface verbatim schema diagnostics with accurate line/column [\#1920](https://github.com/aklivity/zilla/pull/1920) ([jfallows](https://github.com/jfallows))
- feat\(common-protobuf\): stream bytes values across input windows without an adapter buffer [\#1921](https://github.com/aklivity/zilla/pull/1921) ([jfallows](https://github.com/jfallows))
- perf\(common-protobuf\): allocation-free finite float/double parse on the JSON→protobuf write path [\#1922](https://github.com/aklivity/zilla/pull/1922) ([jfallows](https://github.com/jfallows))
- refactor\(common-protobuf\): retire the ProtobufJson staging buffers \(key accumulator + value buffer\) [\#1923](https://github.com/aklivity/zilla/pull/1923) ([jfallows](https://github.com/jfallows))
- perf\(common-avro\): zero-allocation AvroJson scalar streaming + shared Numbers utility [\#1924](https://github.com/aklivity/zilla/pull/1924) ([jfallows](https://github.com/jfallows))
- refactor\(common-protobuf\): use shared common-lang Numbers for float/double parse [\#1925](https://github.com/aklivity/zilla/pull/1925) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): consumer-driven value retention \(accumulate on decline, incremental number validation, fail-closed cap, fragment-aware validator\) [\#1927](https://github.com/aklivity/zilla/pull/1927) ([jfallows](https://github.com/jfallows))
- build\(docker-image\): list common-avro explicitly in zpm manifest [\#1928](https://github.com/aklivity/zilla/pull/1928) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump actions/checkout from 6 to 7 [\#1929](https://github.com/aklivity/zilla/pull/1929) ([dependabot[bot]](https://github.com/apps/dependabot))
- Refactor JsonProjector to use trie-based pointer matching [\#1931](https://github.com/aklivity/zilla/pull/1931) ([jfallows](https://github.com/jfallows))
- Add ModelHandler and ModelPipeline abstractions for data validation [\#1933](https://github.com/aklivity/zilla/pull/1933) ([jfallows](https://github.com/jfallows))
- Introduce BudgetCredit and BudgetDebit handle APIs [\#1934](https://github.com/aklivity/zilla/pull/1934) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): compile JSON Schema pattern with ECMA-262 brace semantics [\#1936](https://github.com/aklivity/zilla/pull/1936) ([jfallows](https://github.com/jfallows))
- Convert test config assertions from JSON to YAML format [\#1938](https://github.com/aklivity/zilla/pull/1938) ([jfallows](https://github.com/jfallows))
- Add common-json dependency to model-protobuf module [\#1939](https://github.com/aklivity/zilla/pull/1939) ([jfallows](https://github.com/jfallows))
- ci\(release\): route Docker Hub pulls through mirror.gcr.io and cache layers in GHCR [\#1940](https://github.com/aklivity/zilla/pull/1940) ([jfallows](https://github.com/jfallows))
- ci\(build\): route Docker Hub pulls through mirror.gcr.io and make PR builds uniform [\#1941](https://github.com/aklivity/zilla/pull/1941) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): generalize the verbatim transform pipeline — validate, prune, inject [\#1943](https://github.com/aklivity/zilla/pull/1943) ([jfallows](https://github.com/jfallows))
- fix\(manager\): pin in-JVM resolver lock factory to fix ZPM install deadlock [\#1944](https://github.com/aklivity/zilla/pull/1944) ([jfallows](https://github.com/jfallows))
- ci: declare Maven Central first to avoid slow aklivity-repo misses [\#1945](https://github.com/aklivity/zilla/pull/1945) ([jfallows](https://github.com/jfallows))
- test\(engine\): make store watch assertion deterministic via reply flush [\#1946](https://github.com/aklivity/zilla/pull/1946) ([jfallows](https://github.com/jfallows))
- Remove Maven Central repository, use Aklivity packages only [\#1947](https://github.com/aklivity/zilla/pull/1947) ([jfallows](https://github.com/jfallows))
- ci: pass docker image between build jobs via artifact instead of cache [\#1948](https://github.com/aklivity/zilla/pull/1948) ([jfallows](https://github.com/jfallows))
- test\(engine\): emit reply flush when store assertion chain completes [\#1949](https://github.com/aklivity/zilla/pull/1949) ([jfallows](https://github.com/jfallows))
- Migrate tshark Docker image to ghcr.io/aklivity registry [\#1950](https://github.com/aklivity/zilla/pull/1950) ([jfallows](https://github.com/jfallows))
- fix\(model\): preserve content across bounded output windows on json/avro/protobuf view paths [\#1951](https://github.com/aklivity/zilla/pull/1951) ([jfallows](https://github.com/jfallows))
- Remove Docker Hub authentication from CI workflows [\#1952](https://github.com/aklivity/zilla/pull/1952) ([jfallows](https://github.com/jfallows))
- fix\(catalog-schema-registry\): strip framing prefix on ModelPipeline read path [\#1953](https://github.com/aklivity/zilla/pull/1953) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): preserve document trailing bytes on the verbatim-forward path [\#1955](https://github.com/aklivity/zilla/pull/1955) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add identity\(\) capability to ModelPipeline [\#1957](https://github.com/aklivity/zilla/pull/1957) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump actions/github-script from 7 to 9 [\#1958](https://github.com/aklivity/zilla/pull/1958) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): Bump actions/download-artifact from 7 to 8 [\#1959](https://github.com/aklivity/zilla/pull/1959) ([dependabot[bot]](https://github.com/apps/dependabot))
- test\(binding-mcp-http\): cover config adapters and prune dead McpHttpState helpers [\#1960](https://github.com/aklivity/zilla/pull/1960) ([jfallows](https://github.com/jfallows))
- refactor\(engine\): remove legacy ValidatorHandler and ConverterHandler SPI [\#1961](https://github.com/aklivity/zilla/pull/1961) ([jfallows](https://github.com/jfallows))
- Enforce store requirement for MQTT server bindings [\#1963](https://github.com/aklivity/zilla/pull/1963) ([jfallows](https://github.com/jfallows))
- feat\(binding-mqtt\)!: require store on mqtt server binding [\#1964](https://github.com/aklivity/zilla/pull/1964) ([jfallows](https://github.com/jfallows))
- ci: share one cached image set across examples tests [\#1965](https://github.com/aklivity/zilla/pull/1965) ([jfallows](https://github.com/jfallows))
- test\(examples\): make smoke-test CI deterministic with readiness gating [\#1966](https://github.com/aklivity/zilla/pull/1966) ([jfallows](https://github.com/jfallows))
- Replace Unsafe with Foreign Function & Memory API in UnsafeBufferEx [\#1968](https://github.com/aklivity/zilla/pull/1968) ([jfallows](https://github.com/jfallows))
- chore\(binding-asyncapi\): remove unused Jackson dependency [\#1971](https://github.com/aklivity/zilla/pull/1971) ([jfallows](https://github.com/jfallows))
- Add scope-based filtering for MCP tools list with guard support [\#1972](https://github.com/aklivity/zilla/pull/1972) ([jfallows](https://github.com/jfallows))
- Enforce --sun-misc-unsafe-memory-access=deny [\#1973](https://github.com/aklivity/zilla/pull/1973) ([jfallows](https://github.com/jfallows))
- Add offline mode support to ZPM cache resolution [\#1974](https://github.com/aklivity/zilla/pull/1974) ([jfallows](https://github.com/jfallows))
- perf\(binding-mcp-http\): stream the proxy request and response paths, removing per-message JSON DOM/String allocations [\#1975](https://github.com/aklivity/zilla/pull/1975) ([jfallows](https://github.com/jfallows))
- Refactor MCP HTTP proxy into kind-specific implementations [\#1977](https://github.com/aklivity/zilla/pull/1977) ([jfallows](https://github.com/jfallows))
- feat\(common-openapi\): hoist OpenAPI model/view/parser API into shared module [\#1978](https://github.com/aklivity/zilla/pull/1978) ([jfallows](https://github.com/jfallows))
- fix\(manager\): generate delegate module-info with strict jdeps validation [\#1979](https://github.com/aklivity/zilla/pull/1979) ([jfallows](https://github.com/jfallows))
- ci\(release\): support/1.x-aware release workflow with major/minor docker tags [\#1981](https://github.com/aklivity/zilla/pull/1981) ([jfallows](https://github.com/jfallows))
- ci\(release\): force Maven to IPv4 and skip tests on release deploy [\#1983](https://github.com/aklivity/zilla/pull/1983) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump ubuntu from jammy-20260509 to jammy-20260627 in /cloud/docker-image/src/main/docker [\#1989](https://github.com/aklivity/zilla/pull/1989) ([dependabot[bot]](https://github.com/apps/dependabot))
- ci\(release\): make CHANGELOG generation resilient to transient failures [\#1990](https://github.com/aklivity/zilla/pull/1990) ([jfallows](https://github.com/jfallows))
- ci\(release\): generalize no-merge/tag-first protection on develop's own release.yml [\#1993](https://github.com/aklivity/zilla/pull/1993) ([jfallows](https://github.com/jfallows))
- feat\(common-openapi\): generic access to x-\* specification extensions [\#1994](https://github.com/aklivity/zilla/pull/1994) ([jfallows](https://github.com/jfallows))
- feat\(manager\): support enabling incubator modules via --incubator [\#1995](https://github.com/aklivity/zilla/pull/1995) ([jfallows](https://github.com/jfallows))
- feat\(common-asyncapi\): hoist AsyncAPI model/view/parser API into shared module [\#1996](https://github.com/aklivity/zilla/pull/1996) ([jfallows](https://github.com/jfallows))
- fix\(common-yaml\): advance parser cursor when materializing getObject\(\)/getValue\(\)/getArray\(\) [\#1998](https://github.com/aklivity/zilla/pull/1998) ([jfallows](https://github.com/jfallows))
- refactor\(common-json\): relocate DirectBufferInputStreamEx to common-agrona [\#2000](https://github.com/aklivity/zilla/pull/2000) ([jfallows](https://github.com/jfallows))
- Refactor AsyncAPI bindings to support generic binding registration [\#2004](https://github.com/aklivity/zilla/pull/2004) ([jfallows](https://github.com/jfallows))
- Add OAuth2 flows and scopes support to OpenAPI security schemes [\#2005](https://github.com/aklivity/zilla/pull/2005) ([jfallows](https://github.com/jfallows))
- Support prefix wildcard extensions in OpenAPI parser [\#2007](https://github.com/aklivity/zilla/pull/2007) ([jfallows](https://github.com/jfallows))
- feat\(common-asyncapi\): generic access to x-\* specification extensions [\#2009](https://github.com/aklivity/zilla/pull/2009) ([jfallows](https://github.com/jfallows))
- Add scope-based extension registration for OpenAPI parser [\#2010](https://github.com/aklivity/zilla/pull/2010) ([jfallows](https://github.com/jfallows))
- Support scoped AsyncAPI extensions [\#2012](https://github.com/aklivity/zilla/pull/2012) ([jfallows](https://github.com/jfallows))
- fix\(examples\): fix flaky grpc.kafka.fanout test and harden zilla healthchecks [\#2013](https://github.com/aklivity/zilla/pull/2013) ([jfallows](https://github.com/jfallows))
- Fix UnsafeBufferEx.asNative\(\) to preserve offset for sub-range wraps [\#2015](https://github.com/aklivity/zilla/pull/2015) ([jfallows](https://github.com/jfallows))
- Bound buffer writes in JSON assembly and staging [\#2024](https://github.com/aklivity/zilla/pull/2024) ([jfallows](https://github.com/jfallows))
- fix\(common-openapi\): resolve full servers\[\] precedence in OpenapiOperationView [\#2026](https://github.com/aklivity/zilla/pull/2026) ([jfallows](https://github.com/jfallows))
- Optimize MemorySegment.copy calls by avoiding wrapper allocation [\#2027](https://github.com/aklivity/zilla/pull/2027) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-openapi\): pick up OpenAPI operation summary and description for generated tools [\#2028](https://github.com/aklivity/zilla/pull/2028) ([jfallows](https://github.com/jfallows))
- Support bulk operation selection by tag and glob pattern [\#2029](https://github.com/aklivity/zilla/pull/2029) ([jfallows](https://github.com/jfallows))
- Remove prompts support from MCP HTTP binding [\#2030](https://github.com/aklivity/zilla/pull/2030) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): resolve terminal-window STARVED to REJECTED [\#2032](https://github.com/aklivity/zilla/pull/2032) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add Binding.validate\(BindingConfig\) SPI hook for config load-time validation [\#2034](https://github.com/aklivity/zilla/pull/2034) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-openapi\): options.resources overrides, resource/template classification, optional query param omission [\#2035](https://github.com/aklivity/zilla/pull/2035) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): support resources/templates/list as a distinct JSON-RPC method [\#2036](https://github.com/aklivity/zilla/pull/2036) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): stream window-fragmented values with no content keyword \(forward-and-suppress\) [\#2037](https://github.com/aklivity/zilla/pull/2037) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): guard fanout initial abort/reset against unopened stream [\#2038](https://github.com/aklivity/zilla/pull/2038) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-http\): release encode/decode slots on every close path [\#2039](https://github.com/aklivity/zilla/pull/2039) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): guard JsonGeneratorImpl's unconditional quote/comma writes [\#2041](https://github.com/aklivity/zilla/pull/2041) ([jfallows](https://github.com/jfallows))
- fix\(common-json,common-avro,common-protobuf\): add room checks to atomic generator writes [\#2042](https://github.com/aklivity/zilla/pull/2042) ([jfallows](https://github.com/jfallows))
- fix\(common-json\): account for double-escaping cost in GENERATE\_ESCAPED width budgets [\#2044](https://github.com/aklivity/zilla/pull/2044) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-openapi\): params: binding map, schemas.input, and path/query/header/cookie rebinding [\#2045](https://github.com/aklivity/zilla/pull/2045) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): support per-tool guarded routes for client kind [\#2047](https://github.com/aklivity/zilla/pull/2047) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mcp-http\): nest body/bodyTemplate into McpHttpBodyConfig [\#2048](https://github.com/aklivity/zilla/pull/2048) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-http\): align route when/guarded semantics with mcp binding [\#2049](https://github.com/aklivity/zilla/pull/2049) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): validate inbound bearer token against guard for kind:server [\#2050](https://github.com/aklivity/zilla/pull/2050) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): agent-callable tool search in mcp proxy with BM25 ranking [\#2051](https://github.com/aklivity/zilla/pull/2051) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): allow anonymous requests to reach unguarded mcp kind:server routes [\#2052](https://github.com/aklivity/zilla/pull/2052) ([jfallows](https://github.com/jfallows))
- feat\(examples\): demonstrate all mcp\* bindings with guarded JWT authorization [\#2053](https://github.com/aklivity/zilla/pull/2053) ([jfallows](https://github.com/jfallows))
- fix\(docker-image\): package binding-mcp-http and binding-mcp-openapi modules [\#2054](https://github.com/aklivity/zilla/pull/2054) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): configurable eager tool set under cache.tools.eager [\#2055](https://github.com/aklivity/zilla/pull/2055) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): thread inherited authorization into guard fallback calls [\#2061](https://github.com/aklivity/zilla/pull/2061) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): fall back to shared cache credentials for hydration south connections [\#2064](https://github.com/aklivity/zilla/pull/2064) ([jfallows](https://github.com/jfallows))
- feat\(common-json\): apply decline-to-N key streaming to related consumers [\#2065](https://github.com/aklivity/zilla/pull/2065) ([jfallows](https://github.com/jfallows))
- binding-mcp-schema-registry: composite mcp\_schema\_registry · client binding [\#2068](https://github.com/aklivity/zilla/pull/2068) ([jfallows](https://github.com/jfallows))
- fix: remove orphaned deprecated config ahead of 2.0.0 [\#2071](https://github.com/aklivity/zilla/pull/2071) ([jfallows](https://github.com/jfallows))
- feat\(binding-asyncapi,binding-openapi-asyncapi\): align route when/with vocabulary with mcp-openapi [\#2072](https://github.com/aklivity/zilla/pull/2072) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): add telemetry events for session lifecycle, bearer auth, and elicitation timeout [\#2074](https://github.com/aklivity/zilla/pull/2074) ([jfallows](https://github.com/jfallows))
- feat\(examples\): demonstrate mcp.proxy tool search and eager tool loading [\#2075](https://github.com/aklivity/zilla/pull/2075) ([jfallows](https://github.com/jfallows))
- Add route filtering by operation tag and glob patterns [\#2076](https://github.com/aklivity/zilla/pull/2076) ([jfallows](https://github.com/jfallows))
- feat\(binding-openapi,binding-asyncapi\): servers subset-selection [\#2079](https://github.com/aklivity/zilla/pull/2079) ([jfallows](https://github.com/jfallows))
- fix\(engine\): defer k3po startable until engine start to close IT startup races [\#2082](https://github.com/aklivity/zilla/pull/2082) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): split search-active catalog into search\_tools/describe\_tool/execute\_tool [\#2083](https://github.com/aklivity/zilla/pull/2083) ([jfallows](https://github.com/jfallows))
- fix\(engine,manager,common-json\): remove parsson from the modular runtime [\#2084](https://github.com/aklivity/zilla/pull/2084) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump maven.version from 3.9.6 to 3.9.16 [\#2088](https://github.com/aklivity/zilla/pull/2088) ([dependabot[bot]](https://github.com/apps/dependabot))
- fix\(build\): don't fail PR on cleanup, skip cleanup if testing failed [\#2098](https://github.com/aklivity/zilla/pull/2098) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-openapi\): support operator-declared guarded routes [\#2105](https://github.com/aklivity/zilla/pull/2105) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump actions/cache from 5 to 6 [\#2106](https://github.com/aklivity/zilla/pull/2106) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): Bump lycheeverse/lychee-action from 2.8.0 to 2.9.0 [\#2107](https://github.com/aklivity/zilla/pull/2107) ([dependabot[bot]](https://github.com/apps/dependabot))
- feat\(engine\): support extension on rejected k3po transport streams [\#2110](https://github.com/aklivity/zilla/pull/2110) ([jfallows](https://github.com/jfallows))
- test\(binding-tcp\): skip IPv6 tests when unavailable in the build environment [\#2111](https://github.com/aklivity/zilla/pull/2111) ([jfallows](https://github.com/jfallows))
- fix\(engine\): skip TrustedTest when javax.net.ssl.trustStore is overridden [\#2112](https://github.com/aklivity/zilla/pull/2112) ([jfallows](https://github.com/jfallows))
- feat\(vault\): resolve every entry when no refs are given [\#2114](https://github.com/aklivity/zilla/pull/2114) ([jfallows](https://github.com/jfallows))
- feat\(engine\): support connect aborted zilla:reset.ext matcher [\#2115](https://github.com/aklivity/zilla/pull/2115) ([jfallows](https://github.com/jfallows))
- fix\(binding-asyncapi,binding-openapi,binding-openapi-asyncapi,binding-mcp-openapi\): close options.\* abstraction leaks and align spec/apiId terminology [\#2128](https://github.com/aklivity/zilla/pull/2128) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): don't reject cache fetch when partition leader isn't known yet [\#2129](https://github.com/aklivity/zilla/pull/2129) ([jfallows](https://github.com/jfallows))
- feat\(common-json,binding-openapi\): OpenAPI Overlay Specification support [\#2130](https://github.com/aklivity/zilla/pull/2130) ([jfallows](https://github.com/jfallows))
- fix\(engine\): stop readonly Engine attach from zeroing live event ring buffers [\#2134](https://github.com/aklivity/zilla/pull/2134) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): support outbound credential injection on kind: client [\#2135](https://github.com/aklivity/zilla/pull/2135) ([jfallows](https://github.com/jfallows))
- feat\(command-logs\): add zilla logs command for engine event readiness checks [\#2136](https://github.com/aklivity/zilla/pull/2136) ([jfallows](https://github.com/jfallows))
- fix\(engine\): stop readonly Engine close from writing engine.stopped event [\#2139](https://github.com/aklivity/zilla/pull/2139) ([jfallows](https://github.com/jfallows))
- fix\(engine\): stop readonly Engine attach from resetting the live tuning file [\#2142](https://github.com/aklivity/zilla/pull/2142) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): retry tools/list hydration forever instead of giving up after 5 attempts [\#2146](https://github.com/aklivity/zilla/pull/2146) ([jfallows](https://github.com/jfallows))
- fix\(binding-openapi-asyncapi\): remove inert asyncapi-side security instead of falling back to it [\#2148](https://github.com/aklivity/zilla/pull/2148) ([jfallows](https://github.com/jfallows))
- fix\(common-asyncapi\): parse channel-level servers scoping and missing server fields [\#2151](https://github.com/aklivity/zilla/pull/2151) ([jfallows](https://github.com/jfallows))
- Canonicalize/un-canonicalize request path at server/client stream-factory boundary [\#2152](https://github.com/aklivity/zilla/pull/2152) ([jfallows](https://github.com/jfallows))
- feat\(docker-image\): put /opt/zilla on PATH [\#2154](https://github.com/aklivity/zilla/pull/2154) ([jfallows](https://github.com/jfallows))
- fix\(binding-tls\): consolidate mutual/trustcacerts defaulting to runtime, after vault resolution [\#2159](https://github.com/aklivity/zilla/pull/2159) ([jfallows](https://github.com/jfallows))
- fix\(binding-asyncapi,binding-openapi,binding-openapi-asyncapi\): close remaining options.\* abstraction leaks, add diagnostic events [\#2161](https://github.com/aklivity/zilla/pull/2161) ([jfallows](https://github.com/jfallows))
- fix\(manager\): preserve uses clauses from real modules merged into the zpm delegate [\#2162](https://github.com/aklivity/zilla/pull/2162) ([jfallows](https://github.com/jfallows))
- ci\(release\): trial aklivity/gitflow-changelog on develop's release flow [\#2165](https://github.com/aklivity/zilla/pull/2165) ([jfallows](https://github.com/jfallows))
- ci\(release\): drive changelog tag-pattern from .gitflow-changelog.yml [\#2166](https://github.com/aklivity/zilla/pull/2166) ([jfallows](https://github.com/jfallows))
- ci\(release\): pin gitflow-changelog to v0, not the WIP branch [\#2168](https://github.com/aklivity/zilla/pull/2168) ([jfallows](https://github.com/jfallows))
- build\(deps\): ignore yasson 3.x on support/1.x [\#2170](https://github.com/aklivity/zilla/pull/2170) ([jfallows](https://github.com/jfallows))
- feat\(ci\): add merge-report workflow [\#2180](https://github.com/aklivity/zilla/pull/2180) ([jfallows](https://github.com/jfallows))
- build\(deps\): Bump body-parser from 2.2.2 to 2.3.0 in /examples/mcp.proxy/url-elicit [\#2181](https://github.com/aklivity/zilla/pull/2181) ([dependabot[bot]](https://github.com/apps/dependabot))
- build: update copyright year to 2026 [\#2183](https://github.com/aklivity/zilla/pull/2183) ([jfallows](https://github.com/jfallows))
- fix\(binding-http\): prevent ReDoS in Basic auth format regex [\#2184](https://github.com/aklivity/zilla/pull/2184) ([jfallows](https://github.com/jfallows))
- refactor\(guard\): rename guard-identity to guard-inline, add Guard aliases [\#2195](https://github.com/aklivity/zilla/pull/2195) ([jfallows](https://github.com/jfallows))
- build\(binding-http\): fix stale copyright year in license header [\#2196](https://github.com/aklivity/zilla/pull/2196) ([jfallows](https://github.com/jfallows))
- docs\(examples\): update http.kafka.oneway.oauthbearer to use inline guard [\#2198](https://github.com/aklivity/zilla/pull/2198) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): remove when.topic route matching for client kind [\#2200](https://github.com/aklivity/zilla/pull/2200) ([jfallows](https://github.com/jfallows))
- feat\(guard-inline\): support format-based splitting of identity and credentials [\#2202](https://github.com/aklivity/zilla/pull/2202) ([jfallows](https://github.com/jfallows))
- test\(binding-mcp-kafka\): add IT coverage for tools/list [\#2209](https://github.com/aklivity/zilla/pull/2209) ([jfallows](https://github.com/jfallows))
- feat\(config\): modularize binding/catalog/guard/vault/exporter/model config into standalone modules [\#2210](https://github.com/aklivity/zilla/pull/2210) ([jfallows](https://github.com/jfallows))
- binding-kafka: generic per-API request/response envelope with ApiVersions negotiation [\#2211](https://github.com/aklivity/zilla/pull/2211) ([jfallows](https://github.com/jfallows))
- fix\(binding-tcp,binding-tls,engine,exporter-otlp\): unify phantom-reply address signaling + stale-binding metrics [\#2213](https://github.com/aklivity/zilla/pull/2213) ([akrambek](https://github.com/akrambek))
- fix\(binding-mcp\): set content-type on deferred JSON-RPC error responses [\#2214](https://github.com/aklivity/zilla/pull/2214) ([jfallows](https://github.com/jfallows))
- Add AsyncAPI channel-binding SPI, writer, and typed document builders [\#2215](https://github.com/aklivity/zilla/pull/2215) ([akrambek](https://github.com/akrambek))
- fix\(binding-mcp-http, common-openapi\): reject/resolve missing tools/call args correctly \(\#2216\) [\#2218](https://github.com/aklivity/zilla/pull/2218) ([jfallows](https://github.com/jfallows))
- fix\(examples/mcp.proxy\): give Karapace-backed test.sh calls the same retry budget as Kafka calls [\#2219](https://github.com/aklivity/zilla/pull/2219) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): MCP spec-compliance fixes \(method-not-found, protocolVersion negotiation\) [\#2221](https://github.com/aklivity/zilla/pull/2221) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): shorten consume timeout once caught up to latest offset [\#2223](https://github.com/aklivity/zilla/pull/2223) ([jfallows](https://github.com/jfallows))
- docs\(agents\): fix flyweight-maven-plugin location in repo layout [\#2224](https://github.com/aklivity/zilla/pull/2224) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-openapi,binding-mcp-http\): support MCP tool annotations [\#2225](https://github.com/aklivity/zilla/pull/2225) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): reject malformed initialize params instead of crashing the worker [\#2226](https://github.com/aklivity/zilla/pull/2226) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): add resources/subscribe, resources/unsubscribe pass-through [\#2227](https://github.com/aklivity/zilla/pull/2227) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: describe\_configs/alter\_configs tools [\#2228](https://github.com/aklivity/zilla/pull/2228) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: add list\_topics, describe\_topic, cluster\_overview tools [\#2229](https://github.com/aklivity/zilla/pull/2229) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-kafka\): add list\_brokers/describe\_cluster MCP tools [\#2230](https://github.com/aklivity/zilla/pull/2230) ([jfallows](https://github.com/jfallows))
- binding-mcp-schema-registry: add kind: proxy variant with operator-declared exit [\#2231](https://github.com/aklivity/zilla/pull/2231) ([jfallows](https://github.com/jfallows))
- feat\(binding-kafka,binding-mcp-kafka\): consumer group management \(\#2125, \#2119\) [\#2232](https://github.com/aklivity/zilla/pull/2232) ([jfallows](https://github.com/jfallows))
- fix\(binding-tcp\): enforce per-route exit requirement for kind: server [\#2241](https://github.com/aklivity/zilla/pull/2241) ([jfallows](https://github.com/jfallows))
- binding-mcp-openapi: add kind: proxy variant with operator-declared exit [\#2242](https://github.com/aklivity/zilla/pull/2242) ([jfallows](https://github.com/jfallows))
- binding-mcp-http: add kind: client and require exit for kind: proxy [\#2243](https://github.com/aklivity/zilla/pull/2243) ([jfallows](https://github.com/jfallows))
- refactor\(binding-kafka\): rename remaining api Response classes with Kafka prefix [\#2244](https://github.com/aklivity/zilla/pull/2244) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): snake\_case create\_topics/delete\_topics tool fields [\#2246](https://github.com/aklivity/zilla/pull/2246) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): rename reset\_offsets group field to group\_id [\#2250](https://github.com/aklivity/zilla/pull/2250) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): correct tool annotations for delete\_topics, alter\_configs, reset\_offsets [\#2251](https://github.com/aklivity/zilla/pull/2251) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: fix tool annotations/field naming, add tool-schema consistency check [\#2252](https://github.com/aklivity/zilla/pull/2252) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): disambiguate colliding tool titles across toolkits [\#2262](https://github.com/aklivity/zilla/pull/2262) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): echo partition/offset in reset\_offsets output [\#2264](https://github.com/aklivity/zilla/pull/2264) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka-connect: new binding exposing Kafka Connect REST API as MCP tools [\#2265](https://github.com/aklivity/zilla/pull/2265) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: real per-tool description and title; binding-mcp-schema-registry: real per-tool description [\#2266](https://github.com/aklivity/zilla/pull/2266) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: add list\_acls, create\_acls, delete\_acls tools [\#2267](https://github.com/aklivity/zilla/pull/2267) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: add describe\_consumer\_group\_lag tool [\#2268](https://github.com/aklivity/zilla/pull/2268) ([jfallows](https://github.com/jfallows))
- refactor\(binding-mcp,binding-mcp-kafka,binding-mcp-openapi,binding-mcp-schema-registry\): unify route condition naming [\#2269](https://github.com/aklivity/zilla/pull/2269) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): fall back to annotations.title for tool title collisions [\#2271](https://github.com/aklivity/zilla/pull/2271) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): use hyphenated type names for mcp-\* bindings [\#2272](https://github.com/aklivity/zilla/pull/2272) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): top-level tool title support, x-zilla-mcp vendor extension [\#2274](https://github.com/aklivity/zilla/pull/2274) ([jfallows](https://github.com/jfallows))
- fix\(engine,binding-mcp-openapi\): fix mcp-kafka-connect hydration bug \(\#2273\) [\#2275](https://github.com/aklivity/zilla/pull/2275) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp-kafka\): populate tools/list securitySchemes from guarded routes [\#2276](https://github.com/aklivity/zilla/pull/2276) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): support x-zilla-mcp.description, use it for mcp-kafka-connect tool descriptions [\#2277](https://github.com/aklivity/zilla/pull/2277) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp\): keep session alive while resources/subscribe pushes notifications [\#2278](https://github.com/aklivity/zilla/pull/2278) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): fix create\_topics schema gaps, drop timeout arg [\#2286](https://github.com/aklivity/zilla/pull/2286) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): normalize topic/partition field naming across tool schemas [\#2287](https://github.com/aklivity/zilla/pull/2287) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: rename produce to produce\_message, add headers input, add structured output \(\#2281\) [\#2288](https://github.com/aklivity/zilla/pull/2288) ([jfallows](https://github.com/jfallows))
- fix\(binding-mcp-kafka\): rename consume to consume\_messages, declare output schema [\#2289](https://github.com/aklivity/zilla/pull/2289) ([jfallows](https://github.com/jfallows))
- fix\(binding-asyncapi\): stop rejecting shrinking WINDOW.maximum when acknowledge advances [\#2291](https://github.com/aklivity/zilla/pull/2291) ([jfallows](https://github.com/jfallows))
- feat\(binding-mcp\): add title to search\_tools, describe\_tool, execute\_tool [\#2292](https://github.com/aklivity/zilla/pull/2292) ([jfallows](https://github.com/jfallows))
- docs: add MIGRATING.md covering 1.x to 2.x backwards-incompatible changes [\#2293](https://github.com/aklivity/zilla/pull/2293) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: split describe\_configs/alter\_configs into topic/broker tools [\#2294](https://github.com/aklivity/zilla/pull/2294) ([jfallows](https://github.com/jfallows))
- binding-mcp-kafka: rename resource\_name to topic/broker\_id per tool [\#2295](https://github.com/aklivity/zilla/pull/2295) ([jfallows](https://github.com/jfallows))
- fix\(examples/mcp.proxy\): retry resource-subscribe-client on missing everything+ resource [\#2296](https://github.com/aklivity/zilla/pull/2296) ([jfallows](https://github.com/jfallows))
- fix\(binding-kafka\): resolve SASL identity/credentials from existing authorization before reauthorizing [\#2301](https://github.com/aklivity/zilla/pull/2301) ([jfallows](https://github.com/jfallows))

## [1.2.4](https://github.com/aklivity/zilla/tree/1.2.4) (2026-05-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.2.3...1.2.4)

**Closed issues:**

- `binding-mcp` support elicitation [\#1739](https://github.com/aklivity/zilla/issues/1739) ([jfallows](https://github.com/jfallows))
- binding-mcp server: align mcp-session-id worker affinity via REDIRECT [\#1761](https://github.com/aklivity/zilla/issues/1761) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Bump github/codeql-action from 3 to 4 [\#1584](https://github.com/aklivity/zilla/pull/1584) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump lycheeverse/lychee-action from 2.7.0 to 2.8.0 [\#1643](https://github.com/aklivity/zilla/pull/1643) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/upload-artifact from 6 to 7 [\#1644](https://github.com/aklivity/zilla/pull/1644) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump alpine from 3.23.2 to 3.23.4 in /cloud/docker-image/src/main/docker [\#1726](https://github.com/aklivity/zilla/pull/1726) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20260109 to jammy-20260410 in /cloud/docker-image/src/main/docker [\#1727](https://github.com/aklivity/zilla/pull/1727) ([dependabot[bot]](https://github.com/apps/dependabot))
- feat\(binding-mcp\): MCP elicitation across server, proxy, and client kinds \(\#1739\) [\#1752](https://github.com/aklivity/zilla/pull/1752) ([jfallows](https://github.com/jfallows))
- Cache Maven repository in release workflow using actions/cache and generated cache key [\#1763](https://github.com/aklivity/zilla/pull/1763) ([jfallows](https://github.com/jfallows))
- mcp: session id alignment + redirect handling and configurable attempts [\#1764](https://github.com/aklivity/zilla/pull/1764) ([jfallows](https://github.com/jfallows))
- Refactor Docker image publishing to use build-push-action [\#1771](https://github.com/aklivity/zilla/pull/1771) ([jfallows](https://github.com/jfallows))

## [1.2.3](https://github.com/aklivity/zilla/tree/1.2.3) (2026-05-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.2.2...1.2.3)

**Merged pull requests:**

- Fix test binding guard auth [\#1762](https://github.com/aklivity/zilla/pull/1762) ([jfallows](https://github.com/jfallows))

## [1.2.2](https://github.com/aklivity/zilla/tree/1.2.2) (2026-05-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.2.1...1.2.2)

**Closed issues:**

- Add REDIRECT control frame to defer affinity routing to sender [\#1753](https://github.com/aklivity/zilla/issues/1753) ([jfallows](https://github.com/jfallows))
- Add RouterFactorySpi for pluggable engine stream factory composition [\#1754](https://github.com/aklivity/zilla/issues/1754) ([jfallows](https://github.com/jfallows))
- binding-http: handle REDIRECT and remove `with.affinity` syntax [\#1756](https://github.com/aklivity/zilla/issues/1756) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-mcp\): SSE response transport \(Streamable HTTP\) [\#1742](https://github.com/aklivity/zilla/pull/1742) ([jfallows](https://github.com/jfallows))
- feat\(engine\): drive guard preauthorize from test binding; resolveId on GuardConfig [\#1743](https://github.com/aklivity/zilla/pull/1743) ([akrambek](https://github.com/akrambek))
- feat\(engine, binding-http\): per-route affinity extraction with worker pinning \(\#1744\) [\#1745](https://github.com/aklivity/zilla/pull/1745) ([jfallows](https://github.com/jfallows))
- support both Claude Code and Codex via hierarchical `AGENTS.md` [\#1747](https://github.com/aklivity/zilla/pull/1747) ([jfallows](https://github.com/jfallows))
- update binding-mcp schema to disable catalog, vault & guarded [\#1748](https://github.com/aklivity/zilla/pull/1748) ([ankitk-me](https://github.com/ankitk-me))
- Update `store-memory` to disable `options` [\#1749](https://github.com/aklivity/zilla/pull/1749) ([ankitk-me](https://github.com/ankitk-me))
- feat\(engine\): add REDIRECT control frame primitive [\#1755](https://github.com/aklivity/zilla/pull/1755) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add RouterFactorySpi for pluggable stream factory composition [\#1757](https://github.com/aklivity/zilla/pull/1757) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): handle REDIRECT and remove `with.affinity` syntax [\#1758](https://github.com/aklivity/zilla/pull/1758) ([jfallows](https://github.com/jfallows))
- feat\(command-dump\): add REDIRECT control frame support [\#1759](https://github.com/aklivity/zilla/pull/1759) ([jfallows](https://github.com/jfallows))
- fix\(engine\): await worker/boss onStart before EngineManager registration [\#1760](https://github.com/aklivity/zilla/pull/1760) ([jfallows](https://github.com/jfallows))

## [1.2.1](https://github.com/aklivity/zilla/tree/1.2.1) (2026-04-30)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.2.0...1.2.1)

**Implemented enhancements:**

- binding-mcp: implement mcp · proxy binding [\#1669](https://github.com/aklivity/zilla/issues/1669) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-mcp\): implement mcp proxy binding [\#1709](https://github.com/aklivity/zilla/pull/1709) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add store reference, preauthorize, and roles on GuardHandler [\#1734](https://github.com/aklivity/zilla/pull/1734) ([akrambek](https://github.com/akrambek))
- feat\(schema\): add entry: false to all binding schemas except kafka-grpc [\#1740](https://github.com/aklivity/zilla/pull/1740) ([ankitk-me](https://github.com/ankitk-me))
- feat\(engine\): add async reauthorize overload on GuardHandler [\#1741](https://github.com/aklivity/zilla/pull/1741) ([akrambek](https://github.com/akrambek))

## [1.2.0](https://github.com/aklivity/zilla/tree/1.2.0) (2026-04-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.1.9...1.2.0)

**Implemented enhancements:**

- binding-mcp: implement mcp · client binding [\#1670](https://github.com/aklivity/zilla/issues/1670) ([jfallows](https://github.com/jfallows))
- binding-http: derive ProxyBeginEx from :authority in HttpBeginEx for stream-driven destination routing [\#1676](https://github.com/aklivity/zilla/issues/1676) ([jfallows](https://github.com/jfallows))
- engine: implement sys: system namespace with built-in egress bindings [\#1677](https://github.com/aklivity/zilla/issues/1677) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(binding-mcp\): implement mcp client binding [\#1711](https://github.com/aklivity/zilla/pull/1711) ([jfallows](https://github.com/jfallows))
- feat\(binding-http\): derive ProxyBeginEx from :authority for stream-driven routing [\#1713](https://github.com/aklivity/zilla/pull/1713) ([jfallows](https://github.com/jfallows))
- feat\(engine\): add sys:http\_client, sys:tls\_client, sys:tcp\_client built-in egress bindings \(\#1677\) [\#1717](https://github.com/aklivity/zilla/pull/1717) ([jfallows](https://github.com/jfallows))
- fix\(binding-tcp\): prevent NPE when retrying accept across contexts [\#1735](https://github.com/aklivity/zilla/pull/1735) ([akrambek](https://github.com/akrambek))
- feat\(flyweight-maven-plugin\): add inject\(Consumer&lt;Builder&gt;\) on generated struct + union builders [\#1738](https://github.com/aklivity/zilla/pull/1738) ([jfallows](https://github.com/jfallows))

## [1.1.9](https://github.com/aklivity/zilla/tree/1.1.9) (2026-04-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.1.8...1.1.9)

**Merged pull requests:**

- test\(engine\): add store operation drivers to TestBinding [\#1732](https://github.com/aklivity/zilla/pull/1732) ([akrambek](https://github.com/akrambek))

## [1.1.8](https://github.com/aklivity/zilla/tree/1.1.8) (2026-04-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.1.7...1.1.8)

**Merged pull requests:**

- feat\(binding-mcp\): implement mcp · server binding [\#1705](https://github.com/aklivity/zilla/pull/1705) ([jfallows](https://github.com/jfallows))
- fix\(ci\): wrap teardown if-expression entirely in ${{ }} [\#1729](https://github.com/aklivity/zilla/pull/1729) ([jfallows](https://github.com/jfallows))
- Enhance metric resolution for raw protocol bindings [\#1730](https://github.com/aklivity/zilla/pull/1730) ([akrambek](https://github.com/akrambek))

## [1.1.7](https://github.com/aklivity/zilla/tree/1.1.7) (2026-04-17)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.1.6...1.1.7)

**Closed issues:**

- `SafeBuffer`: `AtomicBuffer` implementation backed by `MemorySegment` [\#1719](https://github.com/aklivity/zilla/issues/1719) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Support configuration syntax for metrics with arbitrary attributes [\#1696](https://github.com/aklivity/zilla/pull/1696) ([akrambek](https://github.com/akrambek))
- feat\(engine\): add SafeBuffer backed by MemorySegment FFM API [\#1720](https://github.com/aklivity/zilla/pull/1720) ([jfallows](https://github.com/jfallows))
- Enhance metric resolution for raw protocol bindings [\#1725](https://github.com/aklivity/zilla/pull/1725) ([akrambek](https://github.com/akrambek))

## [1.1.6](https://github.com/aklivity/zilla/tree/1.1.6) (2026-04-08)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.1.5...1.1.6)

**Implemented enhancements:**

- engine: add Store concept \(Store, StoreContext, StoreHandler, StoreFactorySpi\) [\#1666](https://github.com/aklivity/zilla/issues/1666) ([jfallows](https://github.com/jfallows))
- store-memory: implement in-process memory store [\#1667](https://github.com/aklivity/zilla/issues/1667) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- feat\(engine\): add Store concept \(Store, StoreContext, StoreHandler, StoreFactorySpi\) [\#1707](https://github.com/aklivity/zilla/pull/1707) ([jfallows](https://github.com/jfallows))
- feat\(store-memory\): implement in-process memory store [\#1710](https://github.com/aklivity/zilla/pull/1710) ([jfallows](https://github.com/jfallows))

## [1.1.5](https://github.com/aklivity/zilla/tree/1.1.5) (2026-04-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.1.4...1.1.5)

**Fixed bugs:**

- OTLP exporter crashes with JsonParsingException when event message contains double quotes [\#1703](https://github.com/aklivity/zilla/issues/1703) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- OTLP exporter to handle event message with special character [\#1704](https://github.com/aklivity/zilla/pull/1704) ([ankitk-me](https://github.com/ankitk-me))

## [1.1.4](https://github.com/aklivity/zilla/tree/1.1.4) (2026-04-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.11...1.1.4)

**Merged pull requests:**

- Bump eclipse-temurin from 21-alpine to 25-alpine in /cloud/docker-image/src/main/docker [\#1574](https://github.com/aklivity/zilla/pull/1574) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.commons:commons-lang3 from 3.17.0 to 3.18.0 in /incubator/command-dump [\#1617](https://github.com/aklivity/zilla/pull/1617) ([dependabot[bot]](https://github.com/apps/dependabot))
- Upgrade to JDK 25 and Agrona 2.4.0 [\#1665](https://github.com/aklivity/zilla/pull/1665) ([jfallows](https://github.com/jfallows))

## [1.0.11](https://github.com/aklivity/zilla/tree/1.0.11) (2026-04-03)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.10...1.0.11)

**Closed issues:**

- Support `zilla start ... --diagnostics-directory` to capture engine state [\#1663](https://github.com/aklivity/zilla/issues/1663) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Fix tls handshake timeout description [\#1691](https://github.com/aklivity/zilla/pull/1691) ([jfallows](https://github.com/jfallows))
- Support capturing engine diagnostics [\#1692](https://github.com/aklivity/zilla/pull/1692) ([ankitk-me](https://github.com/ankitk-me))
- Fix event log cleanup [\#1693](https://github.com/aklivity/zilla/pull/1693) ([jfallows](https://github.com/jfallows))
- Fix kafka cache segment cleanup [\#1694](https://github.com/aklivity/zilla/pull/1694) ([jfallows](https://github.com/jfallows))
- omit examples without test script [\#1695](https://github.com/aklivity/zilla/pull/1695) ([ankitk-me](https://github.com/ankitk-me))

## [1.0.10](https://github.com/aklivity/zilla/tree/1.0.10) (2026-03-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.9...1.0.10)

**Closed issues:**

- Logging strategy for auth errors in `kafka` client binding [\#1662](https://github.com/aklivity/zilla/issues/1662) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- logging for auth errors in kafka client binding [\#1664](https://github.com/aklivity/zilla/pull/1664) ([ankitk-me](https://github.com/ankitk-me))

## [1.0.9](https://github.com/aklivity/zilla/tree/1.0.9) (2026-03-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.7...1.0.9)

**Merged pull requests:**

- Fix connection leak in http1 client [\#1661](https://github.com/aklivity/zilla/pull/1661) ([akrambek](https://github.com/akrambek))

## [1.0.7](https://github.com/aklivity/zilla/tree/1.0.7) (2026-03-17)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.6...1.0.7)

**Merged pull requests:**

- Fix HTTP/1.1 keep-alive stall after 400 error response reset [\#1658](https://github.com/aklivity/zilla/pull/1658) ([akrambek](https://github.com/akrambek))
- Fix Kafka produce idle timeout [\#1659](https://github.com/aklivity/zilla/pull/1659) ([jfallows](https://github.com/jfallows))

## [1.0.6](https://github.com/aklivity/zilla/tree/1.0.6) (2026-03-15)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.4...1.0.6)

**Merged pull requests:**

- Enhance dump command to support explicit initial offsets [\#1654](https://github.com/aklivity/zilla/pull/1654) ([jfallows](https://github.com/jfallows))
- Ensure dump command can advance beyond padding to reach last record [\#1655](https://github.com/aklivity/zilla/pull/1655) ([jfallows](https://github.com/jfallows))
- Reset http 1.1 response when request is reset [\#1656](https://github.com/aklivity/zilla/pull/1656) ([jfallows](https://github.com/jfallows))

## [1.0.4](https://github.com/aklivity/zilla/tree/1.0.4) (2026-03-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.3...1.0.4)

**Merged pull requests:**

- Update README.md [\#1650](https://github.com/aklivity/zilla/pull/1650) ([llukyanov](https://github.com/llukyanov))
- Fix NPE in KafkaClientDescribeFactory when broker returns partial configs [\#1652](https://github.com/aklivity/zilla/pull/1652) ([akrambek](https://github.com/akrambek))
- Fix HTTP 1.1 request flow control sequence [\#1653](https://github.com/aklivity/zilla/pull/1653) ([jfallows](https://github.com/jfallows))

## [1.0.3](https://github.com/aklivity/zilla/tree/1.0.3) (2026-03-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.2...1.0.3)

**Merged pull requests:**

- Fix HTTP 1.1 server binding flow control for GET echo [\#1651](https://github.com/aklivity/zilla/pull/1651) ([jfallows](https://github.com/jfallows))

## [1.0.2](https://github.com/aklivity/zilla/tree/1.0.2) (2026-03-06)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.1...1.0.2)

**Merged pull requests:**

- fix null binding during connection accept [\#1649](https://github.com/aklivity/zilla/pull/1649) ([ankitk-me](https://github.com/ankitk-me))

## [1.0.1](https://github.com/aklivity/zilla/tree/1.0.1) (2026-03-06)

[Full Changelog](https://github.com/aklivity/zilla/compare/1.0.0...1.0.1)

**Fixed bugs:**

- Engine can trigger an `IllegalStateException` during shutdown [\#1646](https://github.com/aklivity/zilla/issues/1646) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- add example `sse.kafka.fanout.filter` [\#1640](https://github.com/aklivity/zilla/pull/1640) ([ankitk-me](https://github.com/ankitk-me))
- Avoid receiving new TCP connections during engine shutdown [\#1647](https://github.com/aklivity/zilla/pull/1647) ([jfallows](https://github.com/jfallows))
- Prevent potential NPE for rejected HTTP 1.1 request with content [\#1648](https://github.com/aklivity/zilla/pull/1648) ([jfallows](https://github.com/jfallows))

## [1.0.0](https://github.com/aklivity/zilla/tree/1.0.0) (2026-02-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.182...1.0.0)

**Merged pull requests:**

- fix link checker github action [\#1641](https://github.com/aklivity/zilla/pull/1641) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.182](https://github.com/aklivity/zilla/tree/0.9.182) (2026-02-06)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.181...0.9.182)

**Closed issues:**

- Support `max-idle-time` for `sse` `server` binding [\#1638](https://github.com/aklivity/zilla/issues/1638) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Support sse server max idle time [\#1639](https://github.com/aklivity/zilla/pull/1639) ([jfallows](https://github.com/jfallows))

## [0.9.181](https://github.com/aklivity/zilla/tree/0.9.181) (2026-01-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.180...0.9.181)

**Merged pull requests:**

- Bump actions/setup-java from 4 to 5 [\#1541](https://github.com/aklivity/zilla/pull/1541) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/checkout from 5 to 6 [\#1619](https://github.com/aklivity/zilla/pull/1619) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/cache from 4 to 5 [\#1621](https://github.com/aklivity/zilla/pull/1621) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/upload-artifact from 5 to 6 [\#1624](https://github.com/aklivity/zilla/pull/1624) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump alpine from 3.23.0 to 3.23.2 in /cloud/docker-image/src/main/docker [\#1625](https://github.com/aklivity/zilla/pull/1625) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20251013 to jammy-20260109 in /cloud/docker-image/src/main/docker [\#1631](https://github.com/aklivity/zilla/pull/1631) ([dependabot[bot]](https://github.com/apps/dependabot))
- Push CHANGELOG commit to develop [\#1634](https://github.com/aklivity/zilla/pull/1634) ([jfallows](https://github.com/jfallows))

## [0.9.180](https://github.com/aklivity/zilla/tree/0.9.180) (2026-01-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.179...0.9.180)

**Fixed bugs:**

- Kafka DescribeConfigs uses API version 0 against brokers \(Kafka 4.1\) that require v1+ [\#1614](https://github.com/aklivity/zilla/issues/1614) ([MultiStorm](https://github.com/MultiStorm))

**Merged pull requests:**

- upgrade DescribeConfigs API `v1` [\#1629](https://github.com/aklivity/zilla/pull/1629) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.179](https://github.com/aklivity/zilla/tree/0.9.179) (2026-01-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.178...0.9.179)

**Merged pull requests:**

- Dynamic context support for resolvers + change nonce generation [\#1632](https://github.com/aklivity/zilla/pull/1632) ([bmaidics](https://github.com/bmaidics))

## [0.9.178](https://github.com/aklivity/zilla/tree/0.9.178) (2026-01-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.177...0.9.178)

**Merged pull requests:**

- Fix config watcher to skip unregistered watch keys [\#1630](https://github.com/aklivity/zilla/pull/1630) ([akrambek](https://github.com/akrambek))

## [0.9.177](https://github.com/aklivity/zilla/tree/0.9.177) (2025-12-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.176...0.9.177)

**Merged pull requests:**

- Fix integer overflow in http client [\#1627](https://github.com/aklivity/zilla/pull/1627) ([akrambek](https://github.com/akrambek))

## [0.9.176](https://github.com/aklivity/zilla/tree/0.9.176) (2025-12-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.175...0.9.176)

**Merged pull requests:**

- Support populating identity override without guarded route [\#1600](https://github.com/aklivity/zilla/pull/1600) ([nageshwaravijay1117](https://github.com/nageshwaravijay1117))
- Correctly send http end when no upgrade header [\#1626](https://github.com/aklivity/zilla/pull/1626) ([bmaidics](https://github.com/bmaidics))

## [0.9.175](https://github.com/aklivity/zilla/tree/0.9.175) (2025-12-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.174...0.9.175)

**Merged pull requests:**

- Include blocking select with timeout in doWork loops [\#1620](https://github.com/aklivity/zilla/pull/1620) ([jfallows](https://github.com/jfallows))

## [0.9.174](https://github.com/aklivity/zilla/tree/0.9.174) (2025-12-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.173...0.9.174)

**Closed issues:**

- Support `model-avro` validation where catalog expects prefix with schema id [\#1611](https://github.com/aklivity/zilla/issues/1611) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Bump actions/checkout from 4 to 5 [\#1535](https://github.com/aklivity/zilla/pull/1535) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/upload-artifact from 4 to 5 [\#1597](https://github.com/aklivity/zilla/pull/1597) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump lycheeverse/lychee-action from 2.4.1 to 2.7.0 [\#1601](https://github.com/aklivity/zilla/pull/1601) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20250404 to jammy-20251013 in /cloud/docker-image/src/main/docker [\#1607](https://github.com/aklivity/zilla/pull/1607) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump alpine from 3.21.3 to 3.23.0 in /cloud/docker-image/src/main/docker [\#1613](https://github.com/aklivity/zilla/pull/1613) ([dependabot[bot]](https://github.com/apps/dependabot))
- `avro` validator implementation with `encoded` strategy [\#1615](https://github.com/aklivity/zilla/pull/1615) ([ankitk-me](https://github.com/ankitk-me))
- Fix testcontainers by upgrading [\#1616](https://github.com/aklivity/zilla/pull/1616) ([jfallows](https://github.com/jfallows))
- Fix command dump pcap timestamps [\#1618](https://github.com/aklivity/zilla/pull/1618) ([jfallows](https://github.com/jfallows))

## [0.9.173](https://github.com/aklivity/zilla/tree/0.9.173) (2025-11-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.172...0.9.173)

**Merged pull requests:**

- Handle abort aborted race condition in IT scripts [\#1608](https://github.com/aklivity/zilla/pull/1608) ([jfallows](https://github.com/jfallows))

## [0.9.172](https://github.com/aklivity/zilla/tree/0.9.172) (2025-11-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.171...0.9.172)

**Merged pull requests:**

- Support catalog handler validate [\#1606](https://github.com/aklivity/zilla/pull/1606) ([jfallows](https://github.com/jfallows))

## [0.9.171](https://github.com/aklivity/zilla/tree/0.9.171) (2025-10-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.170...0.9.171)

**Merged pull requests:**

- Enhance engine extensions API [\#1599](https://github.com/aklivity/zilla/pull/1599) ([jfallows](https://github.com/jfallows))

## [0.9.170](https://github.com/aklivity/zilla/tree/0.9.170) (2025-10-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.169...0.9.170)

**Merged pull requests:**

- Fix filesystem vault in local config [\#1598](https://github.com/aklivity/zilla/pull/1598) ([jfallows](https://github.com/jfallows))

## [0.9.169](https://github.com/aklivity/zilla/tree/0.9.169) (2025-10-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.168...0.9.169)

**Merged pull requests:**

- update `sse.kafka.fanout` to support `jwt` [\#1593](https://github.com/aklivity/zilla/pull/1593) ([ankitk-me](https://github.com/ankitk-me))
- Add basic auth username/password accessor to HTTP server [\#1596](https://github.com/aklivity/zilla/pull/1596) ([bmaidics](https://github.com/bmaidics))

## [0.9.168](https://github.com/aklivity/zilla/tree/0.9.168) (2025-10-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.167...0.9.168)

**Merged pull requests:**

- Fix TestGuardHandler when no attributes are specified [\#1592](https://github.com/aklivity/zilla/pull/1592) ([bmaidics](https://github.com/bmaidics))

## [0.9.167](https://github.com/aklivity/zilla/tree/0.9.167) (2025-10-21)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.166...0.9.167)

**Merged pull requests:**

- support multiple replacer with dynamic pattern [\#1590](https://github.com/aklivity/zilla/pull/1590) ([ankitk-me](https://github.com/ankitk-me))
- Fix http 1.1 client upgrade then close [\#1591](https://github.com/aklivity/zilla/pull/1591) ([jfallows](https://github.com/jfallows))

## [0.9.166](https://github.com/aklivity/zilla/tree/0.9.166) (2025-10-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.165...0.9.166)

**Merged pull requests:**

- Fix http 1.1 client decode of response empty reason phrase [\#1589](https://github.com/aklivity/zilla/pull/1589) ([jfallows](https://github.com/jfallows))

## [0.9.165](https://github.com/aklivity/zilla/tree/0.9.165) (2025-10-15)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.164...0.9.165)

**Merged pull requests:**

- Protobuf2 Model Support in Zilla [\#1548](https://github.com/aklivity/zilla/pull/1548) ([nageshwaravijay1117](https://github.com/nageshwaravijay1117))
- Fix http filesystem module-info [\#1588](https://github.com/aklivity/zilla/pull/1588) ([jfallows](https://github.com/jfallows))

## [0.9.164](https://github.com/aklivity/zilla/tree/0.9.164) (2025-10-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.162...0.9.164)

**Merged pull requests:**

- Append local config if configured [\#1583](https://github.com/aklivity/zilla/pull/1583) ([bmaidics](https://github.com/bmaidics))

## [0.9.162](https://github.com/aklivity/zilla/tree/0.9.162) (2025-10-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.161...0.9.162)

**Merged pull requests:**

- validate attributes in test binding [\#1587](https://github.com/aklivity/zilla/pull/1587) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.161](https://github.com/aklivity/zilla/tree/0.9.161) (2025-10-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.159...0.9.161)

**Closed issues:**

- Support guard attributes [\#1578](https://github.com/aklivity/zilla/issues/1578) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Support guard attributes [\#1582](https://github.com/aklivity/zilla/pull/1582) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.159](https://github.com/aklivity/zilla/tree/0.9.159) (2025-09-30)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.158...0.9.159)

**Closed issues:**

- Support specifying credentials for OTLP exporter [\#1556](https://github.com/aklivity/zilla/issues/1556) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Migrate engine started and stopped to telemetry events [\#1555](https://github.com/aklivity/zilla/pull/1555) ([bmaidics](https://github.com/bmaidics))
- fix schema for catalog modules [\#1557](https://github.com/aklivity/zilla/pull/1557) ([ankitk-me](https://github.com/ankitk-me))
- support secure `otlp` exporter [\#1579](https://github.com/aklivity/zilla/pull/1579) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.158](https://github.com/aklivity/zilla/tree/0.9.158) (2025-09-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.157...0.9.158)

**Merged pull requests:**

- Add engine authorization config [\#1547](https://github.com/aklivity/zilla/pull/1547) ([bmaidics](https://github.com/bmaidics))

## [0.9.157](https://github.com/aklivity/zilla/tree/0.9.157) (2025-09-06)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.156...0.9.157)

**Merged pull requests:**

- Handle slow TCP client handshake [\#1546](https://github.com/aklivity/zilla/pull/1546) ([jfallows](https://github.com/jfallows))
- Default worker capacity calculation fix [\#1550](https://github.com/aklivity/zilla/pull/1550) ([bmaidics](https://github.com/bmaidics))
- Use ephemeral name as sender binding [\#1551](https://github.com/aklivity/zilla/pull/1551) ([jfallows](https://github.com/jfallows))

## [0.9.156](https://github.com/aklivity/zilla/tree/0.9.156) (2025-08-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.155...0.9.156)

**Merged pull requests:**

- Add convenience setter for string field in union or struct builder [\#1545](https://github.com/aklivity/zilla/pull/1545) ([jfallows](https://github.com/jfallows))

## [0.9.155](https://github.com/aklivity/zilla/tree/0.9.155) (2025-08-21)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.154...0.9.155)

**Fixed bugs:**

- Using Maps and Arrays with Avro, cause app to crash due to unsafe memory access operation [\#1525](https://github.com/aklivity/zilla/issues/1525) ([Yoni-Weisberg](https://github.com/Yoni-Weisberg))

**Closed issues:**

- Support PATCH as HTTP method [\#1419](https://github.com/aklivity/zilla/issues/1419) ([Evox145](https://github.com/Evox145))
- Support JWT identity claims for dynamic `http-kafka` and `sse-kafka` topic routing [\#1511](https://github.com/aklivity/zilla/issues/1511) ([hoegertn](https://github.com/hoegertn))

**Merged pull requests:**

- dynamic topic routing based on JWT identity claims [\#1524](https://github.com/aklivity/zilla/pull/1524) ([ankitk-me](https://github.com/ankitk-me))
- config: support padding for arrays and maps in `JSON` view [\#1527](https://github.com/aklivity/zilla/pull/1527) ([ankitk-me](https://github.com/ankitk-me))
- Support http patch [\#1530](https://github.com/aklivity/zilla/pull/1530) ([Qianyu2021](https://github.com/Qianyu2021))
- Use piped input and output stream [\#1531](https://github.com/aklivity/zilla/pull/1531) ([jfallows](https://github.com/jfallows))
- fix `mqtt` & `mqtt-kafka` topic pattern to allow `.` [\#1532](https://github.com/aklivity/zilla/pull/1532) ([ankitk-me](https://github.com/ankitk-me))
- Disable `ws.reflect` example [\#1536](https://github.com/aklivity/zilla/pull/1536) ([jfallows](https://github.com/jfallows))
- Disable tcp.reflect example [\#1540](https://github.com/aklivity/zilla/pull/1540) ([jfallows](https://github.com/jfallows))
- Support remote\_client binding kind [\#1542](https://github.com/aklivity/zilla/pull/1542) ([jfallows](https://github.com/jfallows))

## [0.9.154](https://github.com/aklivity/zilla/tree/0.9.154) (2025-07-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.153...0.9.154)

**Merged pull requests:**

- Support trustcacerts in test binding vault assertions [\#1522](https://github.com/aklivity/zilla/pull/1522) ([jfallows](https://github.com/jfallows))

## [0.9.153](https://github.com/aklivity/zilla/tree/0.9.153) (2025-07-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.152...0.9.153)

**Merged pull requests:**

- Log worker usage instead of utilization [\#1515](https://github.com/aklivity/zilla/pull/1515) ([akrambek](https://github.com/akrambek))

## [0.9.152](https://github.com/aklivity/zilla/tree/0.9.152) (2025-07-08)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.151...0.9.152)

**Fixed bugs:**

- Zilla can appear unhealthy to tcp health check mechanisms at full engine worker utilization [\#1495](https://github.com/aklivity/zilla/issues/1495) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Validate `$ref` in AsyncAPI Schema [\#1466](https://github.com/aklivity/zilla/issues/1466) ([ankitk-me](https://github.com/ankitk-me))
- Validate `$ref` in OpenAPI Schema [\#1467](https://github.com/aklivity/zilla/issues/1467) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- fix: Schema declaration in message & record unresolved `$ref` [\#1488](https://github.com/aklivity/zilla/pull/1488) ([ankitk-me](https://github.com/ankitk-me))
- Support load balancer health check even at full capacity [\#1509](https://github.com/aklivity/zilla/pull/1509) ([akrambek](https://github.com/akrambek))
- record unresolved $ref in OpenAPI [\#1510](https://github.com/aklivity/zilla/pull/1510) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.151](https://github.com/aklivity/zilla/tree/0.9.151) (2025-06-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.150...0.9.151)

**Merged pull requests:**

- Add CRL checks [\#1474](https://github.com/aklivity/zilla/pull/1474) ([bmaidics](https://github.com/bmaidics))

## [0.9.150](https://github.com/aklivity/zilla/tree/0.9.150) (2025-06-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.149...0.9.150)

**Merged pull requests:**

- Ensure matchCN thread safety when engine task parallelism > 1 [\#1503](https://github.com/aklivity/zilla/pull/1503) ([jfallows](https://github.com/jfallows))
- Enhance stdout exporter to include trace id [\#1504](https://github.com/aklivity/zilla/pull/1504) ([jfallows](https://github.com/jfallows))
- Add specific event kind for TLS handshake timeout [\#1505](https://github.com/aklivity/zilla/pull/1505) ([jfallows](https://github.com/jfallows))

## [0.9.149](https://github.com/aklivity/zilla/tree/0.9.149) (2025-06-15)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.148...0.9.149)

**Merged pull requests:**

- Use GaugesLayout for engine worker capacity metric [\#1496](https://github.com/aklivity/zilla/pull/1496) ([jfallows](https://github.com/jfallows))
- Add `engine.workers.capacity` metric and rename other `engine.worker` metrics to `engine.workers` [\#1499](https://github.com/aklivity/zilla/pull/1499) ([jfallows](https://github.com/jfallows))
- Support `engine.worker.capacity.unbounded` configuration [\#1500](https://github.com/aklivity/zilla/pull/1500) ([jfallows](https://github.com/jfallows))
- Report exceptions on zilla start, such as invalid power of 2 for config [\#1501](https://github.com/aklivity/zilla/pull/1501) ([jfallows](https://github.com/jfallows))

## [0.9.148](https://github.com/aklivity/zilla/tree/0.9.148) (2025-06-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.147...0.9.148)

**Merged pull requests:**

- Cancel pending TLS handshake task when streams closed in both directions [\#1497](https://github.com/aklivity/zilla/pull/1497) ([jfallows](https://github.com/jfallows))

## [0.9.147](https://github.com/aklivity/zilla/tree/0.9.147) (2025-06-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.146...0.9.147)

**Merged pull requests:**

- Fix typo increase counter on connection close instead of decreasing it [\#1494](https://github.com/aklivity/zilla/pull/1494) ([akrambek](https://github.com/akrambek))

## [0.9.146](https://github.com/aklivity/zilla/tree/0.9.146) (2025-06-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.145...0.9.146)

**Closed issues:**

- Custom Role Claim Support in Zilla JWT Validation [\#1476](https://github.com/aklivity/zilla/issues/1476) ([JVaghela-Fintech](https://github.com/JVaghela-Fintech))

**Merged pull requests:**

- Update README.md [\#1464](https://github.com/aklivity/zilla/pull/1464) ([anujkarn002](https://github.com/anujkarn002))
- Support custom role claim [\#1492](https://github.com/aklivity/zilla/pull/1492) ([akrambek](https://github.com/akrambek))
- Test missing namespace and binding name [\#1493](https://github.com/aklivity/zilla/pull/1493) ([akrambek](https://github.com/akrambek))

## [0.9.145](https://github.com/aklivity/zilla/tree/0.9.145) (2025-06-05)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.144...0.9.145)

**Merged pull requests:**

- Bump lycheeverse/lychee-action from 2.3.0 to 2.4.1 [\#1473](https://github.com/aklivity/zilla/pull/1473) ([dependabot[bot]](https://github.com/apps/dependabot))
- Support conditional Thread.interrupt\(\) on exception in EngineRule [\#1489](https://github.com/aklivity/zilla/pull/1489) ([jfallows](https://github.com/jfallows))

## [0.9.144](https://github.com/aklivity/zilla/tree/0.9.144) (2025-05-30)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.143...0.9.144)

**Closed issues:**

- Support Overriding `correlation-id` via AsyncAPI Specification [\#1471](https://github.com/aklivity/zilla/issues/1471) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- Overriding `correlation-id` via AsyncAPI Specification [\#1482](https://github.com/aklivity/zilla/pull/1482) ([ankitk-me](https://github.com/ankitk-me))
- Enhance tcp unbinding spec test [\#1483](https://github.com/aklivity/zilla/pull/1483) ([akrambek](https://github.com/akrambek))
- Remove unused gitbook files [\#1484](https://github.com/aklivity/zilla/pull/1484) ([jfallows](https://github.com/jfallows))
- Use flyweights for TLS proxy decoder [\#1485](https://github.com/aklivity/zilla/pull/1485) ([jfallows](https://github.com/jfallows))

## [0.9.143](https://github.com/aklivity/zilla/tree/0.9.143) (2025-05-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.142...0.9.143)

**Closed issues:**

- Collect exportable engine metric representing worker capacity usage for auto scaling [\#1465](https://github.com/aklivity/zilla/issues/1465) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Engine worker metrics support [\#1470](https://github.com/aklivity/zilla/pull/1470) ([akrambek](https://github.com/akrambek))

## [0.9.142](https://github.com/aklivity/zilla/tree/0.9.142) (2025-05-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.141...0.9.142)

**Merged pull requests:**

- Fix large message hashing in http-kafka [\#1480](https://github.com/aklivity/zilla/pull/1480) ([bmaidics](https://github.com/bmaidics))

## [0.9.141](https://github.com/aklivity/zilla/tree/0.9.141) (2025-05-21)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.140...0.9.141)

**Merged pull requests:**

- support dynamic guarded route [\#1478](https://github.com/aklivity/zilla/pull/1478) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.140](https://github.com/aklivity/zilla/tree/0.9.140) (2025-05-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.139...0.9.140)

**Implemented enhancements:**

- Persist gRPC error messages [\#988](https://github.com/aklivity/zilla/issues/988) ([hedhyw](https://github.com/hedhyw))

**Fixed bugs:**

- `curl` fails to connect to `zilla` in `asyncapi.sse.proxy` and `asyncapi.sse.kafka.proxy` examples [\#1417](https://github.com/aklivity/zilla/issues/1417) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- added support for validation in asyncapi.sse flow & example fix [\#1462](https://github.com/aklivity/zilla/pull/1462) ([ankitk-me](https://github.com/ankitk-me))
- fix `asyncapi.sse.kafka.proxy` example & enable `test` [\#1463](https://github.com/aklivity/zilla/pull/1463) ([ankitk-me](https://github.com/ankitk-me))
- Persist gRPC custom error messages [\#1468](https://github.com/aklivity/zilla/pull/1468) ([ankitk-me](https://github.com/ankitk-me))
- Remove `-e` option from `echo` & add `--exclude-internal` in `list` [\#1469](https://github.com/aklivity/zilla/pull/1469) ([ankitk-me](https://github.com/ankitk-me))
- support `guarded` `routes` in TestBindingFactory [\#1477](https://github.com/aklivity/zilla/pull/1477) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.139](https://github.com/aklivity/zilla/tree/0.9.139) (2025-04-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.138...0.9.139)

**Fixed bugs:**

- MQTT client not receiving events in `asyncapi.mqtt.proxy` Example [\#1416](https://github.com/aklivity/zilla/issues/1416) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- Fix `asyncapi.mqtt.proxy` example & enable test [\#1460](https://github.com/aklivity/zilla/pull/1460) ([ankitk-me](https://github.com/ankitk-me))
- Ensure SslEngine delegated task completes with signal … [\#1461](https://github.com/aklivity/zilla/pull/1461) ([jfallows](https://github.com/jfallows))

## [0.9.138](https://github.com/aklivity/zilla/tree/0.9.138) (2025-04-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.137...0.9.138)

**Merged pull requests:**

- Simplify TLS decode loop by inlining decodeHandshakeNeedTask [\#1459](https://github.com/aklivity/zilla/pull/1459) ([jfallows](https://github.com/jfallows))

## [0.9.137](https://github.com/aklivity/zilla/tree/0.9.137) (2025-04-21)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.136...0.9.137)

**Merged pull requests:**

- Use long not int when calculating ack max [\#1458](https://github.com/aklivity/zilla/pull/1458) ([jfallows](https://github.com/jfallows))

## [0.9.136](https://github.com/aklivity/zilla/tree/0.9.136) (2025-04-17)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.135...0.9.136)

**Implemented enhancements:**

- Support implicit `mqtt` topic rewrite scoped by trusted identity [\#421](https://github.com/aklivity/zilla/issues/421) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Support mqtt topics with path parameters required to match guarded identity [\#1382](https://github.com/aklivity/zilla/issues/1382) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- MQTT topics with path parameters required to match guarded identity [\#1387](https://github.com/aklivity/zilla/pull/1387) ([epieffe](https://github.com/epieffe))
- Bump ubuntu from jammy-20250126 to jammy-20250404 in /cloud/docker-image/src/main/docker [\#1453](https://github.com/aklivity/zilla/pull/1453) ([dependabot[bot]](https://github.com/apps/dependabot))
- Use distinct idle strategy instance per agent [\#1457](https://github.com/aklivity/zilla/pull/1457) ([jfallows](https://github.com/jfallows))

## [0.9.135](https://github.com/aklivity/zilla/tree/0.9.135) (2025-04-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.134...0.9.135)

**Fixed bugs:**

- Problem with oneOf ref in schema [\#1418](https://github.com/aklivity/zilla/issues/1418) ([Evox145](https://github.com/Evox145))
- Miscalculating default worker capacity [\#1456](https://github.com/aklivity/zilla/issues/1456) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- enable Incubator features : zilla examples [\#1451](https://github.com/aklivity/zilla/pull/1451) ([ankitk-me](https://github.com/ankitk-me))
- Add `test.sh` for `amqp.reflect` & skip fix required examples [\#1452](https://github.com/aklivity/zilla/pull/1452) ([ankitk-me](https://github.com/ankitk-me))
- support `oneOf` `allOf` & `anyOf` schema in `binding-openapi` & `binding-asyncapi` [\#1454](https://github.com/aklivity/zilla/pull/1454) ([ankitk-me](https://github.com/ankitk-me))
- Fix default worker capacity [\#1455](https://github.com/aklivity/zilla/pull/1455) ([akrambek](https://github.com/akrambek))

## [0.9.134](https://github.com/aklivity/zilla/tree/0.9.134) (2025-04-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.133...0.9.134)

**Merged pull requests:**

- Bump alpine from 3.21.2 to 3.21.3 in /cloud/docker-image/src/main/docker [\#1404](https://github.com/aklivity/zilla/pull/1404) ([dependabot[bot]](https://github.com/apps/dependabot))
- Set TCP flags appropriately to avoid Wireshark TCP dissector errors [\#1442](https://github.com/aklivity/zilla/pull/1442) ([jfallows](https://github.com/jfallows))
- Set default buffer slot capacity to 32K [\#1449](https://github.com/aklivity/zilla/pull/1449) ([akrambek](https://github.com/akrambek))

## [0.9.133](https://github.com/aklivity/zilla/tree/0.9.133) (2025-04-03)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.132...0.9.133)

**Implemented enhancements:**

- Add a GH action to build the head of `develop` and run example tests [\#1263](https://github.com/aklivity/zilla/issues/1263) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Update workflow to run test on PRs & use `develop-SNAPSHOT` image [\#1436](https://github.com/aklivity/zilla/pull/1436) ([ankitk-me](https://github.com/ankitk-me))
- shade jose4j in guard-jwt [\#1447](https://github.com/aklivity/zilla/pull/1447) ([ankitk-me](https://github.com/ankitk-me))
- Enforce worker capacity limit across both client and server tcp connections [\#1448](https://github.com/aklivity/zilla/pull/1448) ([akrambek](https://github.com/akrambek))

## [0.9.132](https://github.com/aklivity/zilla/tree/0.9.132) (2025-04-01)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.131...0.9.132)

**Merged pull requests:**

- Increase task.parallelism by default to match workers [\#1445](https://github.com/aklivity/zilla/pull/1445) ([akrambek](https://github.com/akrambek))
- Bind server socket per core [\#1446](https://github.com/aklivity/zilla/pull/1446) ([akrambek](https://github.com/akrambek))

## [0.9.131](https://github.com/aklivity/zilla/tree/0.9.131) (2025-03-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.130...0.9.131)

**Closed issues:**

- Auto discover available host resources and dynamically set internal limits [\#984](https://github.com/aklivity/zilla/issues/984) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Auto discover available host resources and dynamically set internal limits [\#1438](https://github.com/aklivity/zilla/pull/1438) ([akrambek](https://github.com/akrambek))

## [0.9.130](https://github.com/aklivity/zilla/tree/0.9.130) (2025-03-21)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.129...0.9.130)

**Merged pull requests:**

- Verify varuint32\(n\) unpadded size [\#1440](https://github.com/aklivity/zilla/pull/1440) ([jfallows](https://github.com/jfallows))

## [0.9.129](https://github.com/aklivity/zilla/tree/0.9.129) (2025-03-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.128...0.9.129)

**Merged pull requests:**

- Fix failing test when JVM default locale is not US [\#1359](https://github.com/aklivity/zilla/pull/1359) ([epieffe](https://github.com/epieffe))
- Handle reserved budget in HTTP end frame [\#1430](https://github.com/aklivity/zilla/pull/1430) ([akrambek](https://github.com/akrambek))
- rename: `sse.jwt` example to `sse.proxy.jwt` [\#1435](https://github.com/aklivity/zilla/pull/1435) ([ankitk-me](https://github.com/ankitk-me))
- Enhance core test functions to support padded length varstring [\#1439](https://github.com/aklivity/zilla/pull/1439) ([jfallows](https://github.com/jfallows))

## [0.9.128](https://github.com/aklivity/zilla/tree/0.9.128) (2025-03-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.127...0.9.128)

**Fixed bugs:**

- Uploading more than 40k size file into filesystem doesn't get fully uploaded [\#1420](https://github.com/aklivity/zilla/issues/1420) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- fix: TLS Client debug logging [\#1422](https://github.com/aklivity/zilla/pull/1422) ([ankitk-me](https://github.com/ankitk-me))
- Ignore ztable and zmaterialized views from relavent non z show commands [\#1424](https://github.com/aklivity/zilla/pull/1424) ([akrambek](https://github.com/akrambek))
- Fix data fragmentation in http/1.1 and flowcontrol issue in filesystem [\#1426](https://github.com/aklivity/zilla/pull/1426) ([akrambek](https://github.com/akrambek))
- FLUSH after insert to make SHOW command predictable [\#1427](https://github.com/aklivity/zilla/pull/1427) ([akrambek](https://github.com/akrambek))

## [0.9.127](https://github.com/aklivity/zilla/tree/0.9.127) (2025-03-04)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.126...0.9.127)

**Fixed bugs:**

- zilla crashes with `java.lang.NoClassDefFoundError: com/google/gson/JsonElement` [\#1413](https://github.com/aklivity/zilla/issues/1413) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- fix: NoClassDefFoundError: com/google/gson/JsonElement [\#1414](https://github.com/aklivity/zilla/pull/1414) ([ankitk-me](https://github.com/ankitk-me))
- Allow binding kind proxy to contribute to zilla dump dissector protocol [\#1421](https://github.com/aklivity/zilla/pull/1421) ([jfallows](https://github.com/jfallows))

## [0.9.126](https://github.com/aklivity/zilla/tree/0.9.126) (2025-02-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.125...0.9.126)

**Implemented enhancements:**

- Type boolean possible in schema [\#1408](https://github.com/aklivity/zilla/issues/1408) ([Evox145](https://github.com/Evox145))

**Fixed bugs:**

- Handle double quote when defining the table name in risingwave [\#1379](https://github.com/aklivity/zilla/issues/1379) ([akrambek](https://github.com/akrambek))
- Java Agent Error while sending Data to Open Telemetry Endpoint \(OTEL Endpoint\) [\#1406](https://github.com/aklivity/zilla/issues/1406) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- Bump alpine from 3.21.0 to 3.21.2 in /cloud/docker-image/src/main/docker [\#1367](https://github.com/aklivity/zilla/pull/1367) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20240808 to jammy-20250126 in /cloud/docker-image/src/main/docker [\#1393](https://github.com/aklivity/zilla/pull/1393) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump lycheeverse/lychee-action from 2.2.0 to 2.3.0 [\#1397](https://github.com/aklivity/zilla/pull/1397) ([dependabot[bot]](https://github.com/apps/dependabot))
- Append missing system schema to avoid exposing view in show command [\#1398](https://github.com/aklivity/zilla/pull/1398) ([akrambek](https://github.com/akrambek))
- fix: NPE due to empty Inline Catalog [\#1399](https://github.com/aklivity/zilla/pull/1399) ([ankitk-me](https://github.com/ankitk-me))
- fix: mqtt-kafka routing fix [\#1402](https://github.com/aklivity/zilla/pull/1402) ([ankitk-me](https://github.com/ankitk-me))
- fix: MQTT subscribe routing [\#1403](https://github.com/aklivity/zilla/pull/1403) ([ankitk-me](https://github.com/ankitk-me))
- fix: resolveKind flow for composite binding [\#1407](https://github.com/aklivity/zilla/pull/1407) ([ankitk-me](https://github.com/ankitk-me))
- support boolean model [\#1409](https://github.com/aklivity/zilla/pull/1409) ([ankitk-me](https://github.com/ankitk-me))
- Handle TLS Alert.USER\_CANCELED then deferred Alert.CLOSE\_NOTIFY [\#1411](https://github.com/aklivity/zilla/pull/1411) ([jfallows](https://github.com/jfallows))
- Handle double quote in z prefix resources [\#1412](https://github.com/aklivity/zilla/pull/1412) ([akrambek](https://github.com/akrambek))

## [0.9.125](https://github.com/aklivity/zilla/tree/0.9.125) (2025-02-05)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.124...0.9.125)

**Fixed bugs:**

- Schema Retrieval Failure Causes Validation Error in Zilla [\#1391](https://github.com/aklivity/zilla/issues/1391) ([ankitk-me](https://github.com/ankitk-me))
- Zilla Crashes on invalid request payload [\#1394](https://github.com/aklivity/zilla/issues/1394) ([ankitk-me](https://github.com/ankitk-me))

**Closed issues:**

- Support gRPC client streaming to Kafka directly [\#642](https://github.com/aklivity/zilla/issues/642) ([dudo](https://github.com/dudo))

**Merged pull requests:**

- Support gRPC client stream/unary oneway [\#1384](https://github.com/aklivity/zilla/pull/1384) ([ankitk-me](https://github.com/ankitk-me))
- fix: locale-specific formatting due to `MessageFormat.format()` [\#1390](https://github.com/aklivity/zilla/pull/1390) ([ankitk-me](https://github.com/ankitk-me))
- fix: Zilla Crashes on invalid request payload [\#1395](https://github.com/aklivity/zilla/pull/1395) ([ankitk-me](https://github.com/ankitk-me))
- Use `OpenapiView` and `AsyncapiView` to generate composite namespaces [\#1396](https://github.com/aklivity/zilla/pull/1396) ([jfallows](https://github.com/jfallows))

## [0.9.124](https://github.com/aklivity/zilla/tree/0.9.124) (2025-01-30)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.123...0.9.124)

**Merged pull requests:**

- Use `OpenapiView` to generate composite namespaces [\#1388](https://github.com/aklivity/zilla/pull/1388) ([jfallows](https://github.com/jfallows))

## [0.9.123](https://github.com/aklivity/zilla/tree/0.9.123) (2025-01-29)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.122...0.9.123)

**Implemented enhancements:**

- Allow separate Auth config for Catalog definitions [\#1195](https://github.com/aklivity/zilla/issues/1195) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Support secure schema access [\#1369](https://github.com/aklivity/zilla/pull/1369) ([ankitk-me](https://github.com/ankitk-me))
- Decode network unconditionally when received window on MQTT session stream [\#1386](https://github.com/aklivity/zilla/pull/1386) ([bmaidics](https://github.com/bmaidics))

## [0.9.122](https://github.com/aklivity/zilla/tree/0.9.122) (2025-01-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.121...0.9.122)

**Fixed bugs:**

- Logging wrong accept url when http proxy is configured [\#1380](https://github.com/aklivity/zilla/issues/1380) ([akrambek](https://github.com/akrambek))

**Closed issues:**

- Unify ZFUNCTION and ZSTREAM into a single concept [\#1376](https://github.com/aklivity/zilla/issues/1376) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Unify ZFUNCTION and ZSTREAM into a single concept [\#1377](https://github.com/aklivity/zilla/pull/1377) ([akrambek](https://github.com/akrambek))
- Log accepted before overriding the headers [\#1381](https://github.com/aklivity/zilla/pull/1381) ([akrambek](https://github.com/akrambek))
- Support configurable TLS client SNI validation and handle FQDNs … [\#1383](https://github.com/aklivity/zilla/pull/1383) ([jfallows](https://github.com/jfallows))

## [0.9.121](https://github.com/aklivity/zilla/tree/0.9.121) (2025-01-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.120...0.9.121)

**Merged pull requests:**

- Ignore appending allow origin if already present [\#1371](https://github.com/aklivity/zilla/pull/1371) ([akrambek](https://github.com/akrambek))

## [0.9.120](https://github.com/aklivity/zilla/tree/0.9.120) (2025-01-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.119...0.9.120)

**Merged pull requests:**

- Fix checkstyle in TLS Server [\#1373](https://github.com/aklivity/zilla/pull/1373) ([ankitk-me](https://github.com/ankitk-me))
- Make TLS client HTTPS endpoint identification configurable [\#1375](https://github.com/aklivity/zilla/pull/1375) ([jfallows](https://github.com/jfallows))

## [0.9.119](https://github.com/aklivity/zilla/tree/0.9.119) (2025-01-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.118...0.9.119)

**Merged pull requests:**

- Handle CN with spaces [\#1372](https://github.com/aklivity/zilla/pull/1372) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.118](https://github.com/aklivity/zilla/tree/0.9.118) (2025-01-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.117...0.9.118)

**Merged pull requests:**

- Bump lycheeverse/lychee-action from 2.1.0 to 2.2.0 [\#1358](https://github.com/aklivity/zilla/pull/1358) ([dependabot[bot]](https://github.com/apps/dependabot))
- update extract `CN` logic to handle entry with `CN` in any order [\#1368](https://github.com/aklivity/zilla/pull/1368) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.117](https://github.com/aklivity/zilla/tree/0.9.117) (2025-01-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.116...0.9.117)

**Merged pull requests:**

- Flush the insert to have immediate effect [\#1365](https://github.com/aklivity/zilla/pull/1365) ([akrambek](https://github.com/akrambek))

## [0.9.116](https://github.com/aklivity/zilla/tree/0.9.116) (2025-01-08)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.115...0.9.116)

**Fixed bugs:**

- Asyncapi kafka header extraction expression don’t match zilla yaml expressions  [\#1138](https://github.com/aklivity/zilla/issues/1138) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Zfunction and Zstream support [\#1354](https://github.com/aklivity/zilla/pull/1354) ([akrambek](https://github.com/akrambek))
- Support GSS encrypt request decoding as part of psql 14.15 client [\#1361](https://github.com/aklivity/zilla/pull/1361) ([akrambek](https://github.com/akrambek))
- fix: kafka header extraction expression in composite zilla.yaml [\#1362](https://github.com/aklivity/zilla/pull/1362) ([ankitk-me](https://github.com/ankitk-me))
- Minor bug fixes in zstream [\#1364](https://github.com/aklivity/zilla/pull/1364) ([akrambek](https://github.com/akrambek))

## [0.9.115](https://github.com/aklivity/zilla/tree/0.9.115) (2024-12-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.114...0.9.115)

**Merged pull requests:**

- enabling error reporting using `supplyReporter` [\#1348](https://github.com/aklivity/zilla/pull/1348) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.114](https://github.com/aklivity/zilla/tree/0.9.114) (2024-12-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.113...0.9.114)

**Merged pull requests:**

- Update show commands type oid [\#1357](https://github.com/aklivity/zilla/pull/1357) ([akrambek](https://github.com/akrambek))

## [0.9.113](https://github.com/aklivity/zilla/tree/0.9.113) (2024-12-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.112...0.9.113)

**Merged pull requests:**

- Set correct reserved on flush in risingwave [\#1356](https://github.com/aklivity/zilla/pull/1356) ([akrambek](https://github.com/akrambek))

## [0.9.112](https://github.com/aklivity/zilla/tree/0.9.112) (2024-12-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.111...0.9.112)

**Merged pull requests:**

- Bump org.apache.avro:avro from 1.11.3 to 1.12.0 [\#1290](https://github.com/aklivity/zilla/pull/1290) ([dependabot[bot]](https://github.com/apps/dependabot))
- Improve gRPC parser to allow complex types in optionValue [\#1350](https://github.com/aklivity/zilla/pull/1350) ([bmaidics](https://github.com/bmaidics))
- Ztable support and convert transformation logic to state machine  [\#1352](https://github.com/aklivity/zilla/pull/1352) ([akrambek](https://github.com/akrambek))

## [0.9.111](https://github.com/aklivity/zilla/tree/0.9.111) (2024-12-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.110...0.9.111)

**Merged pull requests:**

- Replace Ivy APIs with embedded Maven during zpmw install [\#1334](https://github.com/aklivity/zilla/pull/1334) ([bmaidics](https://github.com/bmaidics))

## [0.9.110](https://github.com/aklivity/zilla/tree/0.9.110) (2024-12-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.108...0.9.110)

**Merged pull requests:**

- Support ZVIEW command [\#1329](https://github.com/aklivity/zilla/pull/1329) ([akrambek](https://github.com/akrambek))

## [0.9.108](https://github.com/aklivity/zilla/tree/0.9.108) (2024-12-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.107...0.9.108)

**Merged pull requests:**

- Bump ubuntu from jammy-20240530 to jammy-20240808 in /cloud/docker-image/src/main/docker [\#1205](https://github.com/aklivity/zilla/pull/1205) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/checkout from 3 to 4 [\#1219](https://github.com/aklivity/zilla/pull/1219) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump lycheeverse/lychee-action from 1.8.0 to 2.1.0 [\#1325](https://github.com/aklivity/zilla/pull/1325) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump alpine from 3.20.3 to 3.21.0 in /cloud/docker-image/src/main/docker [\#1346](https://github.com/aklivity/zilla/pull/1346) ([dependabot[bot]](https://github.com/apps/dependabot))

## [0.9.107](https://github.com/aklivity/zilla/tree/0.9.107) (2024-12-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.106...0.9.107)

**Merged pull requests:**

- Bump com.google.protobuf:protobuf-java from 3.24.4 to 3.25.5 in /runtime/model-protobuf [\#1257](https://github.com/aklivity/zilla/pull/1257) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.avro:avro from 1.11.3 to 1.11.4 [\#1284](https://github.com/aklivity/zilla/pull/1284) ([dependabot[bot]](https://github.com/apps/dependabot))

## [0.9.106](https://github.com/aklivity/zilla/tree/0.9.106) (2024-12-03)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.105...0.9.106)

**Merged pull requests:**

- Exclude package-info.class from delegate module to avoid empty packages [\#1343](https://github.com/aklivity/zilla/pull/1343) ([jfallows](https://github.com/jfallows))

## [0.9.105](https://github.com/aklivity/zilla/tree/0.9.105) (2024-12-03)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.104...0.9.105)

**Merged pull requests:**

- Json deserialization of nullable fields [\#1342](https://github.com/aklivity/zilla/pull/1342) ([akrambek](https://github.com/akrambek))

## [0.9.104](https://github.com/aklivity/zilla/tree/0.9.104) (2024-12-01)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.103...0.9.104)

**Merged pull requests:**

- Json serialization of nullable fields [\#1341](https://github.com/aklivity/zilla/pull/1341) ([akrambek](https://github.com/akrambek))

## [0.9.103](https://github.com/aklivity/zilla/tree/0.9.103) (2024-11-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.102...0.9.103)

**Merged pull requests:**

- Support `directory` syntax & functionality [\#1323](https://github.com/aklivity/zilla/pull/1323) ([ankitk-me](https://github.com/ankitk-me))
- validate `begin` frame type for `ws` client [\#1332](https://github.com/aklivity/zilla/pull/1332) ([ankitk-me](https://github.com/ankitk-me))
- Enhance test vault and test exporter [\#1333](https://github.com/aklivity/zilla/pull/1333) ([jfallows](https://github.com/jfallows))
- resolve nested `$ref` in schema [\#1337](https://github.com/aklivity/zilla/pull/1337) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.102](https://github.com/aklivity/zilla/tree/0.9.102) (2024-11-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.101...0.9.102)

**Merged pull requests:**

- Support ALTER STREAM and ALTER TABLE transformation [\#1320](https://github.com/aklivity/zilla/pull/1320) ([akrambek](https://github.com/akrambek))
- Fix MQTT binding selecting incorrect publish stream [\#1328](https://github.com/aklivity/zilla/pull/1328) ([bmaidics](https://github.com/bmaidics))

## [0.9.101](https://github.com/aklivity/zilla/tree/0.9.101) (2024-11-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.100...0.9.101)

**Merged pull requests:**

- support file write in binding-filesystem & binding-http-filesystem [\#1300](https://github.com/aklivity/zilla/pull/1300) ([ankitk-me](https://github.com/ankitk-me))
- `number` -> `integer` for `max-age` attribute [\#1316](https://github.com/aklivity/zilla/pull/1316) ([ankitk-me](https://github.com/ankitk-me))
- Support instrumentation via Java agent [\#1321](https://github.com/aklivity/zilla/pull/1321) ([jfallows](https://github.com/jfallows))

## [0.9.100](https://github.com/aklivity/zilla/tree/0.9.100) (2024-10-29)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.99...0.9.100)

**Implemented enhancements:**

- syntax check mqtt topic names and topic filters in zilla.yaml [\#521](https://github.com/aklivity/zilla/issues/521) ([vordimous](https://github.com/vordimous))
- Support `pgsql-kafka` binding [\#1058](https://github.com/aklivity/zilla/issues/1058) ([jfallows](https://github.com/jfallows))
- Replace jsqlparser with antlr grammar [\#1301](https://github.com/aklivity/zilla/issues/1301) ([akrambek](https://github.com/akrambek))

**Fixed bugs:**

- JSON to Protobuf breaks after processing an invalid message [\#1282](https://github.com/aklivity/zilla/issues/1282) ([vordimous](https://github.com/vordimous))
- Zilla `asyncapi.mqtt.kafka.proxy` crash on startup with NPE: Cannot read field "values" because the return value of "...AsyncapiServerVariableResolver.resolve\(String\)" is null [\#1304](https://github.com/aklivity/zilla/issues/1304) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Log missing enviroment variables.  [\#1188](https://github.com/aklivity/zilla/issues/1188) ([vordimous](https://github.com/vordimous))
- `pgsql` `DROP TOPIC` command to `KafkaDeleteTopicsBeginEx` [\#1307](https://github.com/aklivity/zilla/issues/1307) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Support DROP TABLE, STREAM, and MATERIALIZED VIEW [\#1266](https://github.com/aklivity/zilla/pull/1266) ([akrambek](https://github.com/akrambek))
- Upgrade agrona version [\#1281](https://github.com/aklivity/zilla/pull/1281) ([bmaidics](https://github.com/bmaidics))
- protobuf validation failure fix [\#1292](https://github.com/aklivity/zilla/pull/1292) ([ankitk-me](https://github.com/ankitk-me))
- Include prefer wait in watch request even after initial 404 read request [\#1295](https://github.com/aklivity/zilla/pull/1295) ([jfallows](https://github.com/jfallows))
- syntax check mqtt topic names in zilla.yaml [\#1297](https://github.com/aklivity/zilla/pull/1297) ([ankitk-me](https://github.com/ankitk-me))
- Replace jsqlparser with antlr gramma [\#1298](https://github.com/aklivity/zilla/pull/1298) ([akrambek](https://github.com/akrambek))
- Log missing enviroment variables [\#1299](https://github.com/aklivity/zilla/pull/1299) ([ankitk-me](https://github.com/ankitk-me))
- Fix IndexOutOfBoundsException at KafkaCacheClientProduceFactory [\#1303](https://github.com/aklivity/zilla/pull/1303) ([bmaidics](https://github.com/bmaidics))
- pgsql ALTER TOPIC command to register new schema [\#1309](https://github.com/aklivity/zilla/pull/1309) ([akrambek](https://github.com/akrambek))
- Fix kafka cache fetch server retention issue [\#1310](https://github.com/aklivity/zilla/pull/1310) ([bmaidics](https://github.com/bmaidics))
- Add missing dependency [\#1311](https://github.com/aklivity/zilla/pull/1311) ([akrambek](https://github.com/akrambek))
- Support `https` scheme for zilla.yaml config watcher [\#1313](https://github.com/aklivity/zilla/pull/1313) ([jfallows](https://github.com/jfallows))
- Support asyncapi server variables locally and via references [\#1314](https://github.com/aklivity/zilla/pull/1314) ([jfallows](https://github.com/jfallows))

## [0.9.99](https://github.com/aklivity/zilla/tree/0.9.99) (2024-10-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.98...0.9.99)

**Merged pull requests:**

- Support cancel request [\#1293](https://github.com/aklivity/zilla/pull/1293) ([akrambek](https://github.com/akrambek))
- Update advertised protocol version in pgsql server binding [\#1294](https://github.com/aklivity/zilla/pull/1294) ([akrambek](https://github.com/akrambek))

## [0.9.98](https://github.com/aklivity/zilla/tree/0.9.98) (2024-10-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.97...0.9.98)

**Fixed bugs:**

- Propagate error code in risingwave binding that's coming either from pgsql-kafka or risingwave [\#1286](https://github.com/aklivity/zilla/issues/1286) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Increase write buffer size to accomidate longer path [\#1287](https://github.com/aklivity/zilla/pull/1287) ([akrambek](https://github.com/akrambek))
- Propagate error code in risingwave binding that's coming either from pgsql-kafka or risingwave [\#1288](https://github.com/aklivity/zilla/pull/1288) ([akrambek](https://github.com/akrambek))

## [0.9.97](https://github.com/aklivity/zilla/tree/0.9.97) (2024-10-07)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.96...0.9.97)

**Implemented enhancements:**

- Support `insert into` to seed `kafka` messages via `risingwave` binding [\#1274](https://github.com/aklivity/zilla/issues/1274) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Support `jwt` guarded identity via custom token claim [\#1276](https://github.com/aklivity/zilla/issues/1276) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Support insert into to seed kafka messages via risingwave binding [\#1275](https://github.com/aklivity/zilla/pull/1275) ([akrambek](https://github.com/akrambek))
- Support jwt guarded identity via custom token claim [\#1277](https://github.com/aklivity/zilla/pull/1277) ([akrambek](https://github.com/akrambek))
- external udf - python support [\#1278](https://github.com/aklivity/zilla/pull/1278) ([ankitk-me](https://github.com/ankitk-me))
- `pgsql` DROP TOPIC command to KafkaDeleteTopicsBeginEx plus catalog unregister subject [\#1280](https://github.com/aklivity/zilla/pull/1280) ([akrambek](https://github.com/akrambek))

## [0.9.96](https://github.com/aklivity/zilla/tree/0.9.96) (2024-10-01)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.95...0.9.96)

**Implemented enhancements:**

- Support Kafka topics create, alter, delete [\#1059](https://github.com/aklivity/zilla/issues/1059) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- `zilla` Fails to Load Configuration from Specified location if the initial attempts are unsuccessful [\#1226](https://github.com/aklivity/zilla/issues/1226) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

-  Support Kafka topics alter, delete [\#1265](https://github.com/aklivity/zilla/pull/1265) ([akrambek](https://github.com/akrambek))
- Detect config update after initial 404 status [\#1267](https://github.com/aklivity/zilla/pull/1267) ([jfallows](https://github.com/jfallows))
- External header pattern fix [\#1269](https://github.com/aklivity/zilla/pull/1269) ([ankitk-me](https://github.com/ankitk-me))
- Remove produceRecordFramingSize constraints [\#1270](https://github.com/aklivity/zilla/pull/1270) ([akrambek](https://github.com/akrambek))
- create external function issue fix [\#1271](https://github.com/aklivity/zilla/pull/1271) ([ankitk-me](https://github.com/ankitk-me))
- Risingwave and PsqlKafka bug fixes [\#1272](https://github.com/aklivity/zilla/pull/1272) ([akrambek](https://github.com/akrambek))
- Risingwave SInk primary key fix [\#1273](https://github.com/aklivity/zilla/pull/1273) ([akrambek](https://github.com/akrambek))

## [0.9.95](https://github.com/aklivity/zilla/tree/0.9.95) (2024-09-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.94...0.9.95)

**Merged pull requests:**

- Bump alpine from 3.20.2 to 3.20.3 in /cloud/docker-image/src/main/docker [\#1235](https://github.com/aklivity/zilla/pull/1235) ([dependabot[bot]](https://github.com/apps/dependabot))
- Fix KafkaMerged evaluation storage [\#1264](https://github.com/aklivity/zilla/pull/1264) ([bmaidics](https://github.com/bmaidics))

## [0.9.94](https://github.com/aklivity/zilla/tree/0.9.94) (2024-09-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.93...0.9.94)

**Implemented enhancements:**

- Support `catalog` register new schema version [\#1060](https://github.com/aklivity/zilla/issues/1060) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- NPE when a schema isn't found in a schema registry [\#1170](https://github.com/aklivity/zilla/issues/1170) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- `risingwave` binding support [\#1211](https://github.com/aklivity/zilla/pull/1211) ([akrambek](https://github.com/akrambek))
- fix: fix schema syntax and naming [\#1217](https://github.com/aklivity/zilla/pull/1217) ([vordimous](https://github.com/vordimous))
- Support Kafka topic create, alter, delete [\#1234](https://github.com/aklivity/zilla/pull/1234) ([akrambek](https://github.com/akrambek))
- Initialize pgsql-kafka binding [\#1239](https://github.com/aklivity/zilla/pull/1239) ([jfallows](https://github.com/jfallows))
- fix: NPE when a schema isn't found in a schema registry [\#1241](https://github.com/aklivity/zilla/pull/1241) ([ankitk-me](https://github.com/ankitk-me))
- `zilla` build fix [\#1242](https://github.com/aklivity/zilla/pull/1242) ([ankitk-me](https://github.com/ankitk-me))
- Support pgsql-kafka binding [\#1245](https://github.com/aklivity/zilla/pull/1245) ([akrambek](https://github.com/akrambek))
- Support catalog register new schema version [\#1246](https://github.com/aklivity/zilla/pull/1246) ([akrambek](https://github.com/akrambek))
- Ensure extract-key precedes extract-headers … [\#1247](https://github.com/aklivity/zilla/pull/1247) ([jfallows](https://github.com/jfallows))
- create `function` support in `risingwave` binding [\#1248](https://github.com/aklivity/zilla/pull/1248) ([ankitk-me](https://github.com/ankitk-me))
- Fix mqtt abort issue [\#1249](https://github.com/aklivity/zilla/pull/1249) ([bmaidics](https://github.com/bmaidics))
- Describe cluster API Support [\#1250](https://github.com/aklivity/zilla/pull/1250) ([akrambek](https://github.com/akrambek))
- fix: add or update the transforms pattern regex [\#1251](https://github.com/aklivity/zilla/pull/1251) ([vordimous](https://github.com/vordimous))
- fix: use integer for challenge type [\#1252](https://github.com/aklivity/zilla/pull/1252) ([vordimous](https://github.com/vordimous))
- Risingwave demo bug fixes [\#1254](https://github.com/aklivity/zilla/pull/1254) ([akrambek](https://github.com/akrambek))
- Use END instead of ABORT at network end in MQTT [\#1256](https://github.com/aklivity/zilla/pull/1256) ([bmaidics](https://github.com/bmaidics))
- Support risingwave include keyword [\#1259](https://github.com/aklivity/zilla/pull/1259) ([akrambek](https://github.com/akrambek))
- Explicitly set http version for schema registration [\#1260](https://github.com/aklivity/zilla/pull/1260) ([akrambek](https://github.com/akrambek))
- Support embedded risngwave functions [\#1261](https://github.com/aklivity/zilla/pull/1261) ([akrambek](https://github.com/akrambek))
- Fix parsing newline before end of stream [\#1262](https://github.com/aklivity/zilla/pull/1262) ([akrambek](https://github.com/akrambek))

## [0.9.93](https://github.com/aklivity/zilla/tree/0.9.93) (2024-09-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.92...0.9.93)

**Implemented enhancements:**

- Support `pgsql` binding [\#1057](https://github.com/aklivity/zilla/issues/1057) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Investigate connection pool reconnect when Kafka not yet available [\#1153](https://github.com/aklivity/zilla/issues/1153) ([jfallows](https://github.com/jfallows))
- `400 Bad Request` response from Zilla when Using Java HttpClient [\#1192](https://github.com/aklivity/zilla/issues/1192) ([ankitk-me](https://github.com/ankitk-me))
- Using catalog::apicurio triggers unexpected behaviour [\#1202](https://github.com/aklivity/zilla/issues/1202) ([ankitk-me](https://github.com/ankitk-me))
- Zilla OpenAPI not supporting filesystem catalog [\#1225](https://github.com/aklivity/zilla/issues/1225) ([casanova-thiago](https://github.com/casanova-thiago))

**Closed issues:**

- Handle large HTTP headers [\#1046](https://github.com/aklivity/zilla/issues/1046) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Ensure streams are cleaned up on authentication failure… [\#1191](https://github.com/aklivity/zilla/pull/1191) ([jfallows](https://github.com/jfallows))
- Kafka cache client: mark entry dirty at flush before notifying the server to process [\#1193](https://github.com/aklivity/zilla/pull/1193) ([bmaidics](https://github.com/bmaidics))
- Allow content-length header with h2c upgrade [\#1194](https://github.com/aklivity/zilla/pull/1194) ([jfallows](https://github.com/jfallows))
- Compute kafka produce checksum without staging headers [\#1196](https://github.com/aklivity/zilla/pull/1196) ([jfallows](https://github.com/jfallows))
- Fix: Using `asyncapi client` binding trigger NPE & crashes Zilla [\#1197](https://github.com/aklivity/zilla/pull/1197) ([ankitk-me](https://github.com/ankitk-me))
- Initial pgsql binding projects [\#1198](https://github.com/aklivity/zilla/pull/1198) ([jfallows](https://github.com/jfallows))
- Support pgsql binding [\#1200](https://github.com/aklivity/zilla/pull/1200) ([akrambek](https://github.com/akrambek))
- Update mqtt session stream to report correct origin id for zilla dump command [\#1203](https://github.com/aklivity/zilla/pull/1203) ([jfallows](https://github.com/jfallows))
- Ensure id encoding is consistent for encode and decode [\#1204](https://github.com/aklivity/zilla/pull/1204) ([jfallows](https://github.com/jfallows))
- Initial risingwave binding projects [\#1209](https://github.com/aklivity/zilla/pull/1209) ([jfallows](https://github.com/jfallows))
- Disable JVM class sharing to avoid error message during build [\#1210](https://github.com/aklivity/zilla/pull/1210) ([jfallows](https://github.com/jfallows))
- Eclipse IDE import maven projects [\#1212](https://github.com/aklivity/zilla/pull/1212) ([jfallows](https://github.com/jfallows))
- Reduce compile warnings [\#1213](https://github.com/aklivity/zilla/pull/1213) ([jfallows](https://github.com/jfallows))
- Fix incorrect CRC combine in Kafka produce client [\#1214](https://github.com/aklivity/zilla/pull/1214) ([bmaidics](https://github.com/bmaidics))
- Link checker [\#1216](https://github.com/aklivity/zilla/pull/1216) ([vordimous](https://github.com/vordimous))
- Update asyncapi binding module-info to open parser package [\#1227](https://github.com/aklivity/zilla/pull/1227) ([jfallows](https://github.com/jfallows))
- http binding update to support header overrides  at route level [\#1231](https://github.com/aklivity/zilla/pull/1231) ([ankitk-me](https://github.com/ankitk-me))
- Fix incorrect flush acknowledgement in KafkaCacheClientProduceFactory [\#1232](https://github.com/aklivity/zilla/pull/1232) ([bmaidics](https://github.com/bmaidics))
- Mqtt flow control fix [\#1233](https://github.com/aklivity/zilla/pull/1233) ([bmaidics](https://github.com/bmaidics))
- Refactor vault handler [\#1236](https://github.com/aklivity/zilla/pull/1236) ([jfallows](https://github.com/jfallows))

## [0.9.92](https://github.com/aklivity/zilla/tree/0.9.92) (2024-08-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.91...0.9.92)

**Implemented enhancements:**

- Support `extract-key` kafka message transform [\#1176](https://github.com/aklivity/zilla/issues/1176) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Support extract-key kafka message transform  [\#1183](https://github.com/aklivity/zilla/pull/1183) ([akrambek](https://github.com/akrambek))
- Align subject names when using inline catalog [\#1190](https://github.com/aklivity/zilla/pull/1190) ([jfallows](https://github.com/jfallows))

## [0.9.91](https://github.com/aklivity/zilla/tree/0.9.91) (2024-08-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.90...0.9.91)

**Fixed bugs:**

- `asyncapi` binding triggers zilla crash when used with `catalog::apicurio` [\#1185](https://github.com/aklivity/zilla/issues/1185) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- Enables `bindings:asyncapi` to use `catalog::apicurio` [\#1186](https://github.com/aklivity/zilla/pull/1186) ([ankitk-me](https://github.com/ankitk-me))
- Support SKIP\_MANY only kafka headers sequence filter [\#1189](https://github.com/aklivity/zilla/pull/1189) ([jfallows](https://github.com/jfallows))

## [0.9.90](https://github.com/aklivity/zilla/tree/0.9.90) (2024-08-05)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.89...0.9.90)

**Implemented enhancements:**

- Support `extract-headers` kafka message transform [\#1175](https://github.com/aklivity/zilla/issues/1175) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Connecting to Aiven Kafka over TLS Throws an `java.security.InvalidAlgorithmParameterException: the trustAnchors parameter must be non-empty` Error [\#1115](https://github.com/aklivity/zilla/issues/1115) ([vordimous](https://github.com/vordimous))
- Support topic pattern wildcards in `mqtt-kafka` clients [\#1178](https://github.com/aklivity/zilla/issues/1178) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Simplify `sse` support in AsyncAPI specs [\#1151](https://github.com/aklivity/zilla/issues/1151) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- `tls` binding require `vault` and `keys` or `signers` in `options` [\#1159](https://github.com/aklivity/zilla/pull/1159) ([ankitk-me](https://github.com/ankitk-me))
- Bump alpine from 3.20.1 to 3.20.2 in /cloud/docker-image/src/main/docker [\#1165](https://github.com/aklivity/zilla/pull/1165) ([dependabot[bot]](https://github.com/apps/dependabot))
- Add validation for invalid path in http-kafka [\#1168](https://github.com/aklivity/zilla/pull/1168) ([bmaidics](https://github.com/bmaidics))
- Refactor asyncapi binding to simplify SSE asyncapi bindings extension [\#1171](https://github.com/aklivity/zilla/pull/1171) ([jfallows](https://github.com/jfallows))
- Support extract-headers kafka message transform [\#1177](https://github.com/aklivity/zilla/pull/1177) ([akrambek](https://github.com/akrambek))
- Update MQTT wildcard processing for client topic patterns [\#1179](https://github.com/aklivity/zilla/pull/1179) ([jfallows](https://github.com/jfallows))
- Apply minimum mqtt timeout constraint … [\#1180](https://github.com/aklivity/zilla/pull/1180) ([jfallows](https://github.com/jfallows))
- Resolve server binding protocol type dissector … [\#1181](https://github.com/aklivity/zilla/pull/1181) ([jfallows](https://github.com/jfallows))

## [0.9.89](https://github.com/aklivity/zilla/tree/0.9.89) (2024-07-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.88...0.9.89)

**Fixed bugs:**

- Fix WS large message bug [\#725](https://github.com/aklivity/zilla/pull/725) ([bmaidics](https://github.com/bmaidics))
- Avro validation returns 204 and produces blank message [\#1143](https://github.com/aklivity/zilla/issues/1143) ([vordimous](https://github.com/vordimous))
- custom metadata populated by grpc-server missing  [\#1155](https://github.com/aklivity/zilla/issues/1155) ([ankitk-me](https://github.com/ankitk-me))

**Closed issues:**

- Support `grpc` custom metadata pass through [\#730](https://github.com/aklivity/zilla/issues/730) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- grpc custom metadata passthrough implementation [\#1097](https://github.com/aklivity/zilla/pull/1097) ([ankitk-me](https://github.com/ankitk-me))
- Support karapace-schema-registry, schema-registry and apicurio-registry catalogs [\#1134](https://github.com/aklivity/zilla/pull/1134) ([jfallows](https://github.com/jfallows))
- custom metadata populated by grpc-server missing fix [\#1156](https://github.com/aklivity/zilla/pull/1156) ([ankitk-me](https://github.com/ankitk-me))
- Avro validation bug fix [\#1157](https://github.com/aklivity/zilla/pull/1157) ([ankitk-me](https://github.com/ankitk-me))
- grpc: mutable byte arrays to non-static instance fields [\#1160](https://github.com/aklivity/zilla/pull/1160) ([ankitk-me](https://github.com/ankitk-me))
- Kafka debug log fix [\#1163](https://github.com/aklivity/zilla/pull/1163) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.88](https://github.com/aklivity/zilla/tree/0.9.88) (2024-07-15)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.87...0.9.88)

**Implemented enhancements:**

- AsyncAPI `http-kafka` header overrides support [\#1141](https://github.com/aklivity/zilla/issues/1141) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- AsyncAPI sse kafka filtering support [\#1137](https://github.com/aklivity/zilla/issues/1137) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- update ingress values and implementation [\#1142](https://github.com/aklivity/zilla/pull/1142) ([vordimous](https://github.com/vordimous))
- Support http authorization in asyncapi generation [\#1145](https://github.com/aklivity/zilla/pull/1145) ([akrambek](https://github.com/akrambek))
- fix: update readme links [\#1146](https://github.com/aklivity/zilla/pull/1146) ([vordimous](https://github.com/vordimous))
- Support `http-kafka` header overrides from AsyncAPI http operation [\#1147](https://github.com/aklivity/zilla/pull/1147) ([jfallows](https://github.com/jfallows))
- Support `sse-kafka` header filters from AsyncAPI sse operation [\#1148](https://github.com/aklivity/zilla/pull/1148) ([jfallows](https://github.com/jfallows))
- MInor fixes for asyncapi sse-kafka and http-kafka binding support [\#1149](https://github.com/aklivity/zilla/pull/1149) ([akrambek](https://github.com/akrambek))
- Support asyncapi authorization in http kafka and sse kafka [\#1150](https://github.com/aklivity/zilla/pull/1150) ([akrambek](https://github.com/akrambek))

## [0.9.87](https://github.com/aklivity/zilla/tree/0.9.87) (2024-07-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.86...0.9.87)

**Merged pull requests:**

- Support multiple requests with single window ack on shared connection [\#1144](https://github.com/aklivity/zilla/pull/1144) ([jfallows](https://github.com/jfallows))

## [0.9.86](https://github.com/aklivity/zilla/tree/0.9.86) (2024-07-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.85...0.9.86)

**Merged pull requests:**

- Handle incremental key validation when length increases [\#1140](https://github.com/aklivity/zilla/pull/1140) ([akrambek](https://github.com/akrambek))

## [0.9.85](https://github.com/aklivity/zilla/tree/0.9.85) (2024-07-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.84...0.9.85)

**Fixed bugs:**

- Support key validation in kafka asyncapi generation [\#1105](https://github.com/aklivity/zilla/issues/1105) ([akrambek](https://github.com/akrambek))

**Closed issues:**

- Add more context to the Kafka API event code log formatter. [\#1126](https://github.com/aklivity/zilla/issues/1126) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Bump alpine from 3.20.0 to 3.20.1 in /cloud/docker-image/src/main/docker [\#1102](https://github.com/aklivity/zilla/pull/1102) ([dependabot[bot]](https://github.com/apps/dependabot))
- Enhance TLS key pair verification tests [\#1119](https://github.com/aklivity/zilla/pull/1119) ([jfallows](https://github.com/jfallows))
- Support reentrant kafka write key for converter [\#1120](https://github.com/aklivity/zilla/pull/1120) ([jfallows](https://github.com/jfallows))
- Add zilla version command [\#1121](https://github.com/aklivity/zilla/pull/1121) ([bmaidics](https://github.com/bmaidics))
- Bug fixes and improvements to support asyncapi http, sse, and kafka integration [\#1124](https://github.com/aklivity/zilla/pull/1124) ([akrambek](https://github.com/akrambek))
- Enhance Kafka event descriptions [\#1127](https://github.com/aklivity/zilla/pull/1127) ([jfallows](https://github.com/jfallows))
- Detect missing events in test exporter [\#1128](https://github.com/aklivity/zilla/pull/1128) ([jfallows](https://github.com/jfallows))
- fix: Add custom pod labels and fix notes for connection instructions [\#1130](https://github.com/aklivity/zilla/pull/1130) ([vordimous](https://github.com/vordimous))
- Lint helm chart on local builds and PR builds [\#1132](https://github.com/aklivity/zilla/pull/1132) ([jfallows](https://github.com/jfallows))
- Add CatalogConfig.builder\(\) methods [\#1133](https://github.com/aklivity/zilla/pull/1133) ([jfallows](https://github.com/jfallows))
- Ensure SASL handshake occurs for JoinGroupRequest as needed… [\#1139](https://github.com/aklivity/zilla/pull/1139) ([jfallows](https://github.com/jfallows))

## [0.9.84](https://github.com/aklivity/zilla/tree/0.9.84) (2024-06-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.83...0.9.84)

**Fixed bugs:**

- Asyncapi doesn't generate schema for catalog with avro format [\#1104](https://github.com/aklivity/zilla/issues/1104) ([akrambek](https://github.com/akrambek))

**Closed issues:**

- feat: improve troubleshooting capabilities [\#903](https://github.com/aklivity/zilla/issues/903) ([hedhyw](https://github.com/hedhyw))
- Verify public-private key pair obtained from vault used for TLS handshake [\#1073](https://github.com/aklivity/zilla/issues/1073) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Verify public-private tls key pair [\#1108](https://github.com/aklivity/zilla/pull/1108) ([attilakreiner](https://github.com/attilakreiner))
- Add logging of cluster authorization failed error to kafka binding [\#1112](https://github.com/aklivity/zilla/pull/1112) ([attilakreiner](https://github.com/attilakreiner))
- Generate asyncapi  schema catalog with avro, protobuf format support [\#1113](https://github.com/aklivity/zilla/pull/1113) ([akrambek](https://github.com/akrambek))
- Include engine test sources JAR in release [\#1116](https://github.com/aklivity/zilla/pull/1116) ([jfallows](https://github.com/jfallows))
- Require test exporter event properties via test schema [\#1117](https://github.com/aklivity/zilla/pull/1117) ([jfallows](https://github.com/jfallows))
- Use default config when missing [\#1118](https://github.com/aklivity/zilla/pull/1118) ([jfallows](https://github.com/jfallows))

## [0.9.83](https://github.com/aklivity/zilla/tree/0.9.83) (2024-06-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.82...0.9.83)

**Implemented enhancements:**

- Use full Event ID and the event name [\#1013](https://github.com/aklivity/zilla/issues/1013) ([vordimous](https://github.com/vordimous))
- Promote `filesystem` catalog out of incubator [\#1068](https://github.com/aklivity/zilla/issues/1068) ([vordimous](https://github.com/vordimous))

**Fixed bugs:**

- Intermittent NPE when trying to resolve guards [\#994](https://github.com/aklivity/zilla/issues/994) ([bmaidics](https://github.com/bmaidics))
- MqttSessionBeginEx missing packetIds in zilla dump [\#1028](https://github.com/aklivity/zilla/issues/1028) ([bmaidics](https://github.com/bmaidics))
- iNotify error when multiple Zilla instances are started in K8s Pods on a Portainer.io host [\#1081](https://github.com/aklivity/zilla/issues/1081) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Support remote zilla configuration with change detection [\#1061](https://github.com/aklivity/zilla/issues/1061) ([jfallows](https://github.com/jfallows))
- Support filtering by kafka structured value field\(s\) [\#1062](https://github.com/aklivity/zilla/issues/1062) ([jfallows](https://github.com/jfallows))
- Use miliseconds in metrics [\#1069](https://github.com/aklivity/zilla/issues/1069) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- feat: replace static event name with dynamic based on event id [\#1029](https://github.com/aklivity/zilla/pull/1029) ([vordimous](https://github.com/vordimous))
- Fix TlsNetworkIT by adding cipherSuites [\#1043](https://github.com/aklivity/zilla/pull/1043) ([attilakreiner](https://github.com/attilakreiner))
- Bump alpine from 3.19.1 to 3.20.0 in /cloud/docker-image/src/main/docker [\#1047](https://github.com/aklivity/zilla/pull/1047) ([dependabot[bot]](https://github.com/apps/dependabot))
- Added declarative helmfile [\#1054](https://github.com/aklivity/zilla/pull/1054) ([ttimot24](https://github.com/ttimot24))
- Add publish qos max options for mqtt-kafka binding [\#1065](https://github.com/aklivity/zilla/pull/1065) ([bmaidics](https://github.com/bmaidics))
- Fix NPE when trying to resolve guards [\#1067](https://github.com/aklivity/zilla/pull/1067) ([attilakreiner](https://github.com/attilakreiner))
- feat: replace port 8080 with 12345 [\#1070](https://github.com/aklivity/zilla/pull/1070) ([vordimous](https://github.com/vordimous))
- Support remote zilla configuration with change detection [\#1071](https://github.com/aklivity/zilla/pull/1071) ([attilakreiner](https://github.com/attilakreiner))
- Http-Kafka AsyncAPI [\#1072](https://github.com/aklivity/zilla/pull/1072) ([bmaidics](https://github.com/bmaidics))
- Fix mqtt-kafka non compact test [\#1074](https://github.com/aklivity/zilla/pull/1074) ([bmaidics](https://github.com/bmaidics))
- Catalog Handler interface to support dynamic encode padding by length [\#1075](https://github.com/aklivity/zilla/pull/1075) ([ankitk-me](https://github.com/ankitk-me))
- Dynamic decode padding by length fix [\#1078](https://github.com/aklivity/zilla/pull/1078) ([ankitk-me](https://github.com/ankitk-me))
- Bump ubuntu from jammy-20240427 to jammy-20240530 in /cloud/docker-image/src/main/docker [\#1079](https://github.com/aklivity/zilla/pull/1079) ([dependabot[bot]](https://github.com/apps/dependabot))
- Java 17 source compatibility [\#1084](https://github.com/aklivity/zilla/pull/1084) ([jfallows](https://github.com/jfallows))
- SSE asyncapi server, client [\#1085](https://github.com/aklivity/zilla/pull/1085) ([bmaidics](https://github.com/bmaidics))
- Update k3po dependency [\#1086](https://github.com/aklivity/zilla/pull/1086) ([jfallows](https://github.com/jfallows))
- Upgrade zilla docker image to use jdk 22 [\#1088](https://github.com/aklivity/zilla/pull/1088) ([jfallows](https://github.com/jfallows))
- Ensure stdout flush without newline before comparison to expected output [\#1089](https://github.com/aklivity/zilla/pull/1089) ([jfallows](https://github.com/jfallows))
- Await non-empty output before verifying expected vs actual [\#1090](https://github.com/aklivity/zilla/pull/1090) ([jfallows](https://github.com/jfallows))
- Ensure engine closes after stdout generated [\#1091](https://github.com/aklivity/zilla/pull/1091) ([jfallows](https://github.com/jfallows))
- Add sse payload validation [\#1092](https://github.com/aklivity/zilla/pull/1092) ([bmaidics](https://github.com/bmaidics))
- filtering by structured value field\(s\) [\#1093](https://github.com/aklivity/zilla/pull/1093) ([ankitk-me](https://github.com/ankitk-me))
- Implement millisecond conversion to metrics [\#1094](https://github.com/aklivity/zilla/pull/1094) ([attilakreiner](https://github.com/attilakreiner))
- Fix imports [\#1095](https://github.com/aklivity/zilla/pull/1095) ([attilakreiner](https://github.com/attilakreiner))
- Promote catalog-filesystem out of incubator [\#1096](https://github.com/aklivity/zilla/pull/1096) ([attilakreiner](https://github.com/attilakreiner))
- Fix dump mqtt session begin [\#1098](https://github.com/aklivity/zilla/pull/1098) ([attilakreiner](https://github.com/attilakreiner))
- Asyncapi sse kafka proxy [\#1099](https://github.com/aklivity/zilla/pull/1099) ([bmaidics](https://github.com/bmaidics))
- Fix NegativeArraySizeException when receiving mqttFlush [\#1100](https://github.com/aklivity/zilla/pull/1100) ([bmaidics](https://github.com/bmaidics))
- Support special characters for resolving channel ref [\#1101](https://github.com/aklivity/zilla/pull/1101) ([akrambek](https://github.com/akrambek))
- Support engine events and detect config watcher failed [\#1107](https://github.com/aklivity/zilla/pull/1107) ([jfallows](https://github.com/jfallows))
- fix: add volume mounts into the deployment yaml [\#1110](https://github.com/aklivity/zilla/pull/1110) ([vordimous](https://github.com/vordimous))
- Refactor signaler class name [\#1111](https://github.com/aklivity/zilla/pull/1111) ([jfallows](https://github.com/jfallows))

## [0.9.82](https://github.com/aklivity/zilla/tree/0.9.82) (2024-05-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.81...0.9.82)

**Fixed bugs:**

- `http-kafka` will `fetch` messages that have been deleted by a retention policy [\#897](https://github.com/aklivity/zilla/issues/897) ([vordimous](https://github.com/vordimous))
- Zilla crashes with `IllegalArgumentException: cannot accept missingValue` when using `defaultOffset: live` [\#1051](https://github.com/aklivity/zilla/issues/1051) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Fix: http-kafka will fetch messages that have been deleted by a reten… [\#1033](https://github.com/aklivity/zilla/pull/1033) ([ankitk-me](https://github.com/ankitk-me))
- Add detection of non-compacted session topic [\#1044](https://github.com/aklivity/zilla/pull/1044) ([bmaidics](https://github.com/bmaidics))
- Set decoder to ignoreAll after session is taken over by other MQTT client [\#1045](https://github.com/aklivity/zilla/pull/1045) ([bmaidics](https://github.com/bmaidics))
- Support kafka cache bootstrap with topic default offset live [\#1052](https://github.com/aklivity/zilla/pull/1052) ([jfallows](https://github.com/jfallows))
- Queue as different kafka produce request if producerId or producerEpoch varies [\#1053](https://github.com/aklivity/zilla/pull/1053) ([akrambek](https://github.com/akrambek))
- Update to handle catalog IT validation\(resolve schema from subject\) [\#1055](https://github.com/aklivity/zilla/pull/1055) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.81](https://github.com/aklivity/zilla/tree/0.9.81) (2024-05-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.80...0.9.81)

**Implemented enhancements:**

- Split protocol testing into separate ITs for `zilla dump` command [\#958](https://github.com/aklivity/zilla/issues/958) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Telemetry attribute service.name doesn't get sent correctly [\#1007](https://github.com/aklivity/zilla/issues/1007) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Generate `zilla dump` packet captures in timestamp order including across workers [\#959](https://github.com/aklivity/zilla/issues/959) ([jfallows](https://github.com/jfallows))
- Improve Starting Zilla with the CLI [\#1016](https://github.com/aklivity/zilla/issues/1016) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Split protocol testing into separate ITs for zilla dump command [\#989](https://github.com/aklivity/zilla/pull/989) ([attilakreiner](https://github.com/attilakreiner))
- Add zilla context to MQTT consumer groups [\#1035](https://github.com/aklivity/zilla/pull/1035) ([bmaidics](https://github.com/bmaidics))
- Ensure new mqtt subscriptions are not empty [\#1040](https://github.com/aklivity/zilla/pull/1040) ([jfallows](https://github.com/jfallows))
- Sort frames by timestamp in dump command [\#1041](https://github.com/aklivity/zilla/pull/1041) ([attilakreiner](https://github.com/attilakreiner))
- Starting Zilla with the CLI improvement [\#1042](https://github.com/aklivity/zilla/pull/1042) ([ankitk-me](https://github.com/ankitk-me))
- Add service.name attribute to metrics [\#1048](https://github.com/aklivity/zilla/pull/1048) ([attilakreiner](https://github.com/attilakreiner))

## [0.9.80](https://github.com/aklivity/zilla/tree/0.9.80) (2024-05-20)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.79...0.9.80)

**Implemented enhancements:**

- Update bug report template [\#820](https://github.com/aklivity/zilla/pull/820) ([vordimous](https://github.com/vordimous))
- Enhance validation for `openapi` and `asyncapi` bindings [\#950](https://github.com/aklivity/zilla/issues/950) ([jfallows](https://github.com/jfallows))
- Integrate JMH into `tls` binding [\#961](https://github.com/aklivity/zilla/issues/961) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Running zilla with the `kafka-grpc` binding in a cluster with multiple instances results in each instance delivering a message to the configured `remote_server` [\#882](https://github.com/aklivity/zilla/issues/882) ([vordimous](https://github.com/vordimous))
- Flow control issue in openapi binding [\#1004](https://github.com/aklivity/zilla/issues/1004) ([akrambek](https://github.com/akrambek))
- Zilla crashes with `IllegalArgumentException` when an Avro payload is fetched as `json` [\#1025](https://github.com/aklivity/zilla/issues/1025) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Report unused properties based on binding definition [\#808](https://github.com/aklivity/zilla/issues/808) ([vordimous](https://github.com/vordimous))
- Resiliently handle `karapace` catalog unreachable [\#937](https://github.com/aklivity/zilla/issues/937) ([jfallows](https://github.com/jfallows))
- Resiliently handle `apicurio` catalog unreachable [\#938](https://github.com/aklivity/zilla/issues/938) ([jfallows](https://github.com/jfallows))
- Support `mqtt` access log [\#945](https://github.com/aklivity/zilla/issues/945) ([jfallows](https://github.com/jfallows))
- Remove `zilla generate` command [\#960](https://github.com/aklivity/zilla/issues/960) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Bump org.agrona:agrona from 1.6.0 to 1.21.1 [\#890](https://github.com/aklivity/zilla/pull/890) ([dependabot[bot]](https://github.com/apps/dependabot))
- binding config schema validation for unused properties [\#929](https://github.com/aklivity/zilla/pull/929) ([ankitk-me](https://github.com/ankitk-me))
- Use format to construct get openapi operation for async rquest [\#967](https://github.com/aklivity/zilla/pull/967) ([akrambek](https://github.com/akrambek))
- Support reading empty file payload [\#976](https://github.com/aklivity/zilla/pull/976) ([jfallows](https://github.com/jfallows))
- unify caching across workers to maximize cache hits [\#977](https://github.com/aklivity/zilla/pull/977) ([ankitk-me](https://github.com/ankitk-me))
- Fix multiple exporters issue [\#978](https://github.com/aklivity/zilla/pull/978) ([attilakreiner](https://github.com/attilakreiner))
- MqttKafka publish intern fix [\#979](https://github.com/aklivity/zilla/pull/979) ([bmaidics](https://github.com/bmaidics))
- `echo` `server` handshake benchmark [\#980](https://github.com/aklivity/zilla/pull/980) ([akrambek](https://github.com/akrambek))
- Remove event script in favor of handshake script [\#981](https://github.com/aklivity/zilla/pull/981) ([attilakreiner](https://github.com/attilakreiner))
- Support multiple specs in asyncapi binding [\#982](https://github.com/aklivity/zilla/pull/982) ([bmaidics](https://github.com/bmaidics))
- Update Java build matrix [\#983](https://github.com/aklivity/zilla/pull/983) ([jfallows](https://github.com/jfallows))
- Bump alpine from 3.19.0 to 3.19.1 in /cloud/docker-image/src/main/docker [\#986](https://github.com/aklivity/zilla/pull/986) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20240111 to jammy-20240416 in /cloud/docker-image/src/main/docker [\#987](https://github.com/aklivity/zilla/pull/987) ([dependabot[bot]](https://github.com/apps/dependabot))
- `tls`  `client/server/echo` handshake benchmark  [\#990](https://github.com/aklivity/zilla/pull/990) ([akrambek](https://github.com/akrambek))
- Add MQTT client authentication [\#992](https://github.com/aklivity/zilla/pull/992) ([bmaidics](https://github.com/bmaidics))
- MQTT Websocket bugfix [\#993](https://github.com/aklivity/zilla/pull/993) ([bmaidics](https://github.com/bmaidics))
- Bump org.bitbucket.b\_c:jose4j from 0.9.3 to 0.9.6 [\#995](https://github.com/aklivity/zilla/pull/995) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20240416 to jammy-20240427 in /cloud/docker-image/src/main/docker [\#996](https://github.com/aklivity/zilla/pull/996) ([dependabot[bot]](https://github.com/apps/dependabot))
- Support asyncapi mqtt streetlights mapping to kafka streetlights [\#997](https://github.com/aklivity/zilla/pull/997) ([bmaidics](https://github.com/bmaidics))
- Enhancing validation for openapi and asyncapi bindings [\#1001](https://github.com/aklivity/zilla/pull/1001) ([ankitk-me](https://github.com/ankitk-me))
- Fix secure http detection in OpenAPI [\#1002](https://github.com/aklivity/zilla/pull/1002) ([bmaidics](https://github.com/bmaidics))
- Support multiple specs in openapi binding [\#1005](https://github.com/aklivity/zilla/pull/1005) ([bmaidics](https://github.com/bmaidics))
- Support multiple specs in openapi-asyncapi binding [\#1008](https://github.com/aklivity/zilla/pull/1008) ([bmaidics](https://github.com/bmaidics))
- Support configuration of timestamps in zilla transport for k3po [\#1009](https://github.com/aklivity/zilla/pull/1009) ([jfallows](https://github.com/jfallows))
- Remove generate command [\#1010](https://github.com/aklivity/zilla/pull/1010) ([attilakreiner](https://github.com/attilakreiner))
- Generate correct crc32c value for the messages with different produceId [\#1011](https://github.com/aklivity/zilla/pull/1011) ([akrambek](https://github.com/akrambek))
- Increase mqtt client id limit to 256 [\#1015](https://github.com/aklivity/zilla/pull/1015) ([bmaidics](https://github.com/bmaidics))
- Bump commons-cli:commons-cli from 1.6.0 to 1.7.0 [\#1020](https://github.com/aklivity/zilla/pull/1020) ([dependabot[bot]](https://github.com/apps/dependabot))
- Unsubscribe on partition reassignment [\#1021](https://github.com/aklivity/zilla/pull/1021) ([akrambek](https://github.com/akrambek))
- MQTT clients access log implementation [\#1023](https://github.com/aklivity/zilla/pull/1023) ([ankitk-me](https://github.com/ankitk-me))
- Use binding id instead of route Id for resolved Id [\#1026](https://github.com/aklivity/zilla/pull/1026) ([akrambek](https://github.com/akrambek))
- catalog:apicurio - unify caching across workers to maximize cache hits [\#1027](https://github.com/aklivity/zilla/pull/1027) ([ankitk-me](https://github.com/ankitk-me))
- Use flyweight fields instead of class fields for control [\#1030](https://github.com/aklivity/zilla/pull/1030) ([akrambek](https://github.com/akrambek))
- Honor MQTT clean start at QoS2 produce [\#1031](https://github.com/aklivity/zilla/pull/1031) ([bmaidics](https://github.com/bmaidics))
- Bump junit.version from 5.10.1 to 5.10.2 [\#1032](https://github.com/aklivity/zilla/pull/1032) ([dependabot[bot]](https://github.com/apps/dependabot))
- Fix typo to send abort on abort instead of end [\#1036](https://github.com/aklivity/zilla/pull/1036) ([akrambek](https://github.com/akrambek))
- Handle & calculate complex schema padding [\#1038](https://github.com/aklivity/zilla/pull/1038) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.79](https://github.com/aklivity/zilla/tree/0.9.79) (2024-04-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.78...0.9.79)

**Fixed bugs:**

- Fix k3po does not reload labels when labels file size decreases [\#972](https://github.com/aklivity/zilla/pull/972) ([bmaidics](https://github.com/bmaidics))

**Merged pull requests:**

- Implement filesystem catalog [\#962](https://github.com/aklivity/zilla/pull/962) ([bmaidics](https://github.com/bmaidics))
- Add vault parameter to exporter [\#966](https://github.com/aklivity/zilla/pull/966) ([attilakreiner](https://github.com/attilakreiner))
- Use default kafka client id for kafka client instance id [\#968](https://github.com/aklivity/zilla/pull/968) ([jfallows](https://github.com/jfallows))
- Support config for mqtt publish qos max [\#971](https://github.com/aklivity/zilla/pull/971) ([jfallows](https://github.com/jfallows))

## [0.9.78](https://github.com/aklivity/zilla/tree/0.9.78) (2024-04-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.77...0.9.78)

**Merged pull requests:**

- Ensure binding types are populated for `zilla dump` to dissect protocol-specific frames [\#928](https://github.com/aklivity/zilla/pull/928) ([attilakreiner](https://github.com/attilakreiner))

## [0.9.77](https://github.com/aklivity/zilla/tree/0.9.77) (2024-04-15)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.76...0.9.77)

**Merged pull requests:**

- README Docs links and formatting fixes [\#926](https://github.com/aklivity/zilla/pull/926) ([vordimous](https://github.com/vordimous))
- zilla dump : bindings not found in /var/runtime/zilla directory [\#927](https://github.com/aklivity/zilla/pull/927) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.76](https://github.com/aklivity/zilla/tree/0.9.76) (2024-04-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.75...0.9.76)

**Merged pull requests:**

- Fix helm chart logo URL [\#920](https://github.com/aklivity/zilla/pull/920) ([attilakreiner](https://github.com/attilakreiner))
- Fix validation bug [\#922](https://github.com/aklivity/zilla/pull/922) ([akrambek](https://github.com/akrambek))
- Convert non-null payloads only, … [\#923](https://github.com/aklivity/zilla/pull/923) ([jfallows](https://github.com/jfallows))
- IT to validate null message in binding-kafka with Model configured  [\#925](https://github.com/aklivity/zilla/pull/925) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.75](https://github.com/aklivity/zilla/tree/0.9.75) (2024-04-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.74...0.9.75)

**Implemented enhancements:**

- Integrate `openapi` and `asyncapi` with `catalog` [\#813](https://github.com/aklivity/zilla/issues/813) ([jfallows](https://github.com/jfallows))
- Promote components out of incubator [\#879](https://github.com/aklivity/zilla/issues/879) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Error in JsonValidatorHandler when the remote registry can't be accessed [\#817](https://github.com/aklivity/zilla/issues/817) ([attilakreiner](https://github.com/attilakreiner))

**Closed issues:**

- Support HTTP prefer async with OpenAPI [\#876](https://github.com/aklivity/zilla/issues/876) ([jfallows](https://github.com/jfallows))
- Support specific server in OpenAPI spec in `openapi` binding [\#877](https://github.com/aklivity/zilla/issues/877) ([jfallows](https://github.com/jfallows))
- Helm chart QoL improvements [\#884](https://github.com/aklivity/zilla/issues/884) ([vordimous](https://github.com/vordimous))
- Support logging of events caused by Model [\#887](https://github.com/aklivity/zilla/issues/887) ([ankitk-me](https://github.com/ankitk-me))

**Merged pull requests:**

- Integer Validator improvement to support OpenAPI & AsyncAPI specs [\#830](https://github.com/aklivity/zilla/pull/830) ([ankitk-me](https://github.com/ankitk-me))
- Update README.md [\#867](https://github.com/aklivity/zilla/pull/867) ([llukyanov](https://github.com/llukyanov))
- Support metrics in openapi and asyncapi [\#868](https://github.com/aklivity/zilla/pull/868) ([akrambek](https://github.com/akrambek))
- Fix metrics [\#869](https://github.com/aklivity/zilla/pull/869) ([attilakreiner](https://github.com/attilakreiner))
- Support logging of schema without expressions [\#871](https://github.com/aklivity/zilla/pull/871) ([jfallows](https://github.com/jfallows))
- Schema fixes + avoiding duplicate reply begin on mqtt-kafka subscribe stream [\#872](https://github.com/aklivity/zilla/pull/872) ([bmaidics](https://github.com/bmaidics))
- String Validator improvement to support OpenAPI & AsyncAPI specs [\#873](https://github.com/aklivity/zilla/pull/873) ([ankitk-me](https://github.com/ankitk-me))
- Event logs for Model [\#874](https://github.com/aklivity/zilla/pull/874) ([ankitk-me](https://github.com/ankitk-me))
- Number Validator improvement to support OpenAPI & AsyncAPI specs [\#875](https://github.com/aklivity/zilla/pull/875) ([ankitk-me](https://github.com/ankitk-me))
- Support specific server in AsyncAPI spec in asyncapi binding [\#883](https://github.com/aklivity/zilla/pull/883) ([bmaidics](https://github.com/bmaidics))
- Support specific server in OpenAPI spec in openapi binding [\#888](https://github.com/aklivity/zilla/pull/888) ([akrambek](https://github.com/akrambek))
- zilla crash while using model-json and schema is not found [\#889](https://github.com/aklivity/zilla/pull/889) ([ankitk-me](https://github.com/ankitk-me))
- Cleanup warnings for JDK 21 tools [\#891](https://github.com/aklivity/zilla/pull/891) ([jfallows](https://github.com/jfallows))
- Support BindingConfig attach and detach of composite namespaces [\#892](https://github.com/aklivity/zilla/pull/892) ([jfallows](https://github.com/jfallows))
- Support karapace catalog [\#893](https://github.com/aklivity/zilla/pull/893) ([bmaidics](https://github.com/bmaidics))
- Asyncapi mqtt improvements [\#898](https://github.com/aklivity/zilla/pull/898) ([bmaidics](https://github.com/bmaidics))
-  Support HTTP prefer async with OpenAPI [\#899](https://github.com/aklivity/zilla/pull/899) ([akrambek](https://github.com/akrambek))
- Integrate openapi and asyncapi with catalog [\#900](https://github.com/aklivity/zilla/pull/900) ([akrambek](https://github.com/akrambek))
- Update helm chart [\#901](https://github.com/aklivity/zilla/pull/901) ([attilakreiner](https://github.com/attilakreiner))
- Update schema to fix leaking implementation details [\#904](https://github.com/aklivity/zilla/pull/904) ([ankitk-me](https://github.com/ankitk-me))
- Remove name from asyncapi.specs.servers [\#906](https://github.com/aklivity/zilla/pull/906) ([bmaidics](https://github.com/bmaidics))
- Support latest version in Apicurio [\#907](https://github.com/aklivity/zilla/pull/907) ([bmaidics](https://github.com/bmaidics))
- Fix schema validation parsing [\#909](https://github.com/aklivity/zilla/pull/909) ([akrambek](https://github.com/akrambek))
- Use per worker registration for composite namespaces [\#910](https://github.com/aklivity/zilla/pull/910) ([jfallows](https://github.com/jfallows))
- openapi-asyncapi route bug fixes [\#911](https://github.com/aklivity/zilla/pull/911) ([akrambek](https://github.com/akrambek))
- Fix pom.xml for helm-chart [\#912](https://github.com/aklivity/zilla/pull/912) ([attilakreiner](https://github.com/attilakreiner))
- Add apicurio latest version test [\#914](https://github.com/aklivity/zilla/pull/914) ([bmaidics](https://github.com/bmaidics))
- Handle race condition between k3po and engine… [\#915](https://github.com/aklivity/zilla/pull/915) ([jfallows](https://github.com/jfallows))
- Ignore case while checking guard type [\#916](https://github.com/aklivity/zilla/pull/916) ([akrambek](https://github.com/akrambek))
- Promote components out of incubator [\#917](https://github.com/aklivity/zilla/pull/917) ([jfallows](https://github.com/jfallows))
- Fix remaing jwt issues [\#918](https://github.com/aklivity/zilla/pull/918) ([akrambek](https://github.com/akrambek))

## [0.9.74](https://github.com/aklivity/zilla/tree/0.9.74) (2024-03-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.73...0.9.74)

**Merged pull requests:**

- Support non-404 status codes on authorization failure [\#864](https://github.com/aklivity/zilla/pull/864) ([jfallows](https://github.com/jfallows))
- Fix http header value offset [\#865](https://github.com/aklivity/zilla/pull/865) ([akrambek](https://github.com/akrambek))

## [0.9.73](https://github.com/aklivity/zilla/tree/0.9.73) (2024-03-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.72...0.9.73)

**Merged pull requests:**

- Support guarded qname for composite namespaces [\#857](https://github.com/aklivity/zilla/pull/857) ([jfallows](https://github.com/jfallows))
- Fix qvault on asyncapi composite binding [\#858](https://github.com/aklivity/zilla/pull/858) ([bmaidics](https://github.com/bmaidics))
- Populate guarded qname for composite namespaces [\#860](https://github.com/aklivity/zilla/pull/860) ([jfallows](https://github.com/jfallows))
- Openapi bug fixes [\#861](https://github.com/aklivity/zilla/pull/861) ([akrambek](https://github.com/akrambek))
- Resolve top level namespace guards in composite namespaces [\#862](https://github.com/aklivity/zilla/pull/862) ([jfallows](https://github.com/jfallows))
- Read buffer pool size from file when readonly [\#863](https://github.com/aklivity/zilla/pull/863) ([jfallows](https://github.com/jfallows))

## [0.9.72](https://github.com/aklivity/zilla/tree/0.9.72) (2024-03-17)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.71...0.9.72)

**Merged pull requests:**

- Fix exporter-otlp schema [\#852](https://github.com/aklivity/zilla/pull/852) ([attilakreiner](https://github.com/attilakreiner))
- Conditionally release buffer slot on clean up [\#854](https://github.com/aklivity/zilla/pull/854) ([akrambek](https://github.com/akrambek))
- Fail when failed to acquire budget index [\#855](https://github.com/aklivity/zilla/pull/855) ([bmaidics](https://github.com/bmaidics))
- Log http access event before validation in both http/1.1 and h2 [\#856](https://github.com/aklivity/zilla/pull/856) ([jfallows](https://github.com/jfallows))

## [0.9.71](https://github.com/aklivity/zilla/tree/0.9.71) (2024-03-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.70...0.9.71)

**Fixed bugs:**

- Zilla Quickstart gRPC RouteGuide service hangs after lots of messages [\#719](https://github.com/aklivity/zilla/issues/719) ([vordimous](https://github.com/vordimous))
- Openapi and asyncapi parsers throw a null pointer when a none 0 patch version is used. [\#841](https://github.com/aklivity/zilla/issues/841) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Support remote logging of events via `otlp` [\#785](https://github.com/aklivity/zilla/issues/785) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Add Apicurio catalog [\#827](https://github.com/aklivity/zilla/pull/827) ([bmaidics](https://github.com/bmaidics))
- Add event logs to open telemetry exporter [\#839](https://github.com/aklivity/zilla/pull/839) ([attilakreiner](https://github.com/attilakreiner))
- Fix mosquitto\_pub fails validation with a valid message [\#840](https://github.com/aklivity/zilla/pull/840) ([bmaidics](https://github.com/bmaidics))
- Fix patch detection in openapi and asyncapi [\#843](https://github.com/aklivity/zilla/pull/843) ([akrambek](https://github.com/akrambek))
- Implement JoinGroup request as first class stream [\#844](https://github.com/aklivity/zilla/pull/844) ([akrambek](https://github.com/akrambek))
- CacheProduceIT.shouldRejectMessageValues nondeterministic failure fix [\#845](https://github.com/aklivity/zilla/pull/845) ([ankitk-me](https://github.com/ankitk-me))
- Fix binding metadata for composite bindings [\#847](https://github.com/aklivity/zilla/pull/847) ([attilakreiner](https://github.com/attilakreiner))
- Use correct offset when response has no record set [\#849](https://github.com/aklivity/zilla/pull/849) ([akrambek](https://github.com/akrambek))
- Support verbose output of internally generated composite namespaces [\#850](https://github.com/aklivity/zilla/pull/850) ([jfallows](https://github.com/jfallows))
- Add key filter support in openapi asyncapi mapping [\#851](https://github.com/aklivity/zilla/pull/851) ([akrambek](https://github.com/akrambek))

## [0.9.70](https://github.com/aklivity/zilla/tree/0.9.70) (2024-03-06)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.69...0.9.70)

**Fixed bugs:**

- Zilla crashes when a lot of MQTT clients are connected [\#762](https://github.com/aklivity/zilla/issues/762) ([vordimous](https://github.com/vordimous))
- Using parameter expansion in bash doesn't work in the docker containers.  [\#829](https://github.com/aklivity/zilla/issues/829) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Refactoring event logs [\#821](https://github.com/aklivity/zilla/pull/821) ([attilakreiner](https://github.com/attilakreiner))
- Fix NPE in connection pool due to race condition [\#828](https://github.com/aklivity/zilla/pull/828) ([akrambek](https://github.com/akrambek))
- Simplify zilla shell script logic for sh on container images [\#831](https://github.com/aklivity/zilla/pull/831) ([jfallows](https://github.com/jfallows))
- Stabilize Asyncapi test with race condition [\#832](https://github.com/aklivity/zilla/pull/832) ([bmaidics](https://github.com/bmaidics))
- Fix options name, port resolving [\#833](https://github.com/aklivity/zilla/pull/833) ([bmaidics](https://github.com/bmaidics))

## [0.9.69](https://github.com/aklivity/zilla/tree/0.9.69) (2024-03-04)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.68...0.9.69)

**Implemented enhancements:**

- Support parameters in KafkaTopicsConfig [\#809](https://github.com/aklivity/zilla/pull/809) ([bmaidics](https://github.com/bmaidics))

**Fixed bugs:**

- Zilla is validating `env` vars before replacing them.  [\#795](https://github.com/aklivity/zilla/issues/795) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Support local logging of events caused by external actors [\#679](https://github.com/aklivity/zilla/issues/679) ([jfallows](https://github.com/jfallows))
- Support `asyncapi` `mqtt` proxy using `asyncapi.yaml` [\#738](https://github.com/aklivity/zilla/issues/738) ([jfallows](https://github.com/jfallows))
- Support `openapi` `http` proxy using `openapi.yaml` [\#740](https://github.com/aklivity/zilla/issues/740) ([jfallows](https://github.com/jfallows))
- Support `http` to `kafka` proxy using `openapi.yaml` and `asyncapi.yaml` [\#742](https://github.com/aklivity/zilla/issues/742) ([jfallows](https://github.com/jfallows))
- Use dedicated env var to enable Incubator features [\#800](https://github.com/aklivity/zilla/issues/800) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Support local logging of events [\#755](https://github.com/aklivity/zilla/pull/755) ([attilakreiner](https://github.com/attilakreiner))
- Support asyncapi mqtt proxy using asyncapi.yaml [\#764](https://github.com/aklivity/zilla/pull/764) ([bmaidics](https://github.com/bmaidics))
- Support openapi http proxy using openapi.yaml [\#778](https://github.com/aklivity/zilla/pull/778) ([akrambek](https://github.com/akrambek))
- Zilla is validating env vars before replacing them [\#797](https://github.com/aklivity/zilla/pull/797) ([akrambek](https://github.com/akrambek))
- Fix kafka sasl schema validation to support expressions [\#798](https://github.com/aklivity/zilla/pull/798) ([akrambek](https://github.com/akrambek))
- Support asyncapi http proxy using asyncapi.yaml [\#799](https://github.com/aklivity/zilla/pull/799) ([bmaidics](https://github.com/bmaidics))
- Support k3po ephemeral option [\#801](https://github.com/aklivity/zilla/pull/801) ([akrambek](https://github.com/akrambek))
- Kafka asyncapi client [\#804](https://github.com/aklivity/zilla/pull/804) ([bmaidics](https://github.com/bmaidics))
- Include config exception cause [\#805](https://github.com/aklivity/zilla/pull/805) ([jfallows](https://github.com/jfallows))
- Include qualified vault name on binding [\#806](https://github.com/aklivity/zilla/pull/806) ([jfallows](https://github.com/jfallows))
- Structured models require `catalog` config [\#807](https://github.com/aklivity/zilla/pull/807) ([ankitk-me](https://github.com/ankitk-me))
- Support http to kafka proxy using openapi.yaml and asyncapi.yaml [\#810](https://github.com/aklivity/zilla/pull/810) ([akrambek](https://github.com/akrambek))
- Use env var to add incubator java option [\#811](https://github.com/aklivity/zilla/pull/811) ([vordimous](https://github.com/vordimous))
- Fix kafka client composite resolvedId [\#816](https://github.com/aklivity/zilla/pull/816) ([bmaidics](https://github.com/bmaidics))
- MQTT-Kafka asyncapi proxy [\#818](https://github.com/aklivity/zilla/pull/818) ([bmaidics](https://github.com/bmaidics))
- Add incubating annotation for stdout exporter [\#819](https://github.com/aklivity/zilla/pull/819) ([jfallows](https://github.com/jfallows))
- Fix early flush sending for retained stream [\#822](https://github.com/aklivity/zilla/pull/822) ([bmaidics](https://github.com/bmaidics))
- Fix NPE in KafkaSignalStream [\#823](https://github.com/aklivity/zilla/pull/823) ([bmaidics](https://github.com/bmaidics))
- Asyncapi catalog implementation [\#825](https://github.com/aklivity/zilla/pull/825) ([bmaidics](https://github.com/bmaidics))
- Asyncapi and Openapi bug fixes [\#826](https://github.com/aklivity/zilla/pull/826) ([akrambek](https://github.com/akrambek))

## [0.9.68](https://github.com/aklivity/zilla/tree/0.9.68) (2024-02-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.67...0.9.68)

**Merged pull requests:**

- Require group host and port for `kafka` coordinator-specific streams [\#794](https://github.com/aklivity/zilla/pull/794) ([jfallows](https://github.com/jfallows))

## [0.9.67](https://github.com/aklivity/zilla/tree/0.9.67) (2024-02-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.66...0.9.67)

**Implemented enhancements:**

- Support inbound message transformation from `json` to `protobuf` [\#457](https://github.com/aklivity/zilla/issues/457) ([jfallows](https://github.com/jfallows))
- Support outbound message transformation from `protobuf` to `json` [\#458](https://github.com/aklivity/zilla/issues/458) ([jfallows](https://github.com/jfallows))
- Catalog cache TTL implementation [\#658](https://github.com/aklivity/zilla/pull/658) ([ankitk-me](https://github.com/ankitk-me))

**Fixed bugs:**

- `tls binding` should handle `null` key returned from `vault` [\#395](https://github.com/aklivity/zilla/issues/395) ([jfallows](https://github.com/jfallows))
- `mqtt-kafka` binding uses 2 different consumer groups per `mqtt` client [\#698](https://github.com/aklivity/zilla/issues/698) ([jfallows](https://github.com/jfallows))
- Limit sharding to mqtt 5 [\#760](https://github.com/aklivity/zilla/pull/760) ([bmaidics](https://github.com/bmaidics))
- Zilla crashes when it tries to send flush on retain stream [\#770](https://github.com/aklivity/zilla/issues/770) ([akrambek](https://github.com/akrambek))
- Fix zilla crash when it tries to send flush on retain stream [\#784](https://github.com/aklivity/zilla/pull/784) ([bmaidics](https://github.com/bmaidics))
- TLSv1.3 client handshake stall [\#791](https://github.com/aklivity/zilla/issues/791) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Support obtaining `protobuf` schemas from `schema registry` for `grpc` services [\#697](https://github.com/aklivity/zilla/issues/697) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Validator Interface Update & Converter Changes [\#533](https://github.com/aklivity/zilla/pull/533) ([ankitk-me](https://github.com/ankitk-me))
- Protobuf Validation & Conversion [\#691](https://github.com/aklivity/zilla/pull/691) ([ankitk-me](https://github.com/ankitk-me))
- Improve mqtt-kafka to use only one kafka consumer group per mqtt client. [\#727](https://github.com/aklivity/zilla/pull/727) ([akrambek](https://github.com/akrambek))
- Catch up dump command with kafka extension changes [\#728](https://github.com/aklivity/zilla/pull/728) ([attilakreiner](https://github.com/attilakreiner))
- migrating from Validator to Converter [\#729](https://github.com/aklivity/zilla/pull/729) ([ankitk-me](https://github.com/ankitk-me))
- Mqtt-kafka single group support cont [\#731](https://github.com/aklivity/zilla/pull/731) ([akrambek](https://github.com/akrambek))
- Qos2 idempotent producer [\#733](https://github.com/aklivity/zilla/pull/733) ([bmaidics](https://github.com/bmaidics))
- Fragment validator interface & implementation [\#735](https://github.com/aklivity/zilla/pull/735) ([ankitk-me](https://github.com/ankitk-me))
- Bump actions/cache from 3 to 4 [\#748](https://github.com/aklivity/zilla/pull/748) ([dependabot[bot]](https://github.com/apps/dependabot))
- Support obtaining protobuf schemas from schema registry for grpc services [\#757](https://github.com/aklivity/zilla/pull/757) ([akrambek](https://github.com/akrambek))
- Json Fragment Validator Implementation [\#761](https://github.com/aklivity/zilla/pull/761) ([ankitk-me](https://github.com/ankitk-me))
- model and view changes [\#763](https://github.com/aklivity/zilla/pull/763) ([ankitk-me](https://github.com/ankitk-me))
- feature/schema-registry catchup with develop [\#765](https://github.com/aklivity/zilla/pull/765) ([ankitk-me](https://github.com/ankitk-me))
- Model specific cache detect schema change update [\#767](https://github.com/aklivity/zilla/pull/767) ([ankitk-me](https://github.com/ankitk-me))
- HTTP response bug fix and other minor refactoring [\#769](https://github.com/aklivity/zilla/pull/769) ([ankitk-me](https://github.com/ankitk-me))
- TTL based cache update cleanup [\#772](https://github.com/aklivity/zilla/pull/772) ([ankitk-me](https://github.com/ankitk-me))
- Refactoring supplyValidator to MqttServerFactory [\#773](https://github.com/aklivity/zilla/pull/773) ([ankitk-me](https://github.com/ankitk-me))
-  Skip invalid Kafka messages during Fetch [\#774](https://github.com/aklivity/zilla/pull/774) ([ankitk-me](https://github.com/ankitk-me))
- update docker-image pom.xml to refer model modules [\#775](https://github.com/aklivity/zilla/pull/775) ([ankitk-me](https://github.com/ankitk-me))
- Refactor to use kafka server config per client network stream… [\#777](https://github.com/aklivity/zilla/pull/777) ([jfallows](https://github.com/jfallows))
- Handle unknown vault keys in tls binding [\#779](https://github.com/aklivity/zilla/pull/779) ([jfallows](https://github.com/jfallows))
- Supply client id by host only, and move defaulting to caller [\#780](https://github.com/aklivity/zilla/pull/780) ([jfallows](https://github.com/jfallows))
-  Log validation failure of HTTP messages \(stdout\) [\#781](https://github.com/aklivity/zilla/pull/781) ([ankitk-me](https://github.com/ankitk-me))
- Align affinity for kafka group coordinator [\#788](https://github.com/aklivity/zilla/pull/788) ([jfallows](https://github.com/jfallows))
- Refactor NamespacedId to public API [\#789](https://github.com/aklivity/zilla/pull/789) ([jfallows](https://github.com/jfallows))
- Support TLSv1.3 handshake completion [\#790](https://github.com/aklivity/zilla/pull/790) ([jfallows](https://github.com/jfallows))
- Simplify TLSv1.3 handshake check [\#792](https://github.com/aklivity/zilla/pull/792) ([jfallows](https://github.com/jfallows))

## [0.9.66](https://github.com/aklivity/zilla/tree/0.9.66) (2024-01-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.65...0.9.66)

**Fixed bugs:**

- Schema validation fails before the `${{env.*}}` parameters have been removed [\#583](https://github.com/aklivity/zilla/issues/583) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- Support incubator features preview in zilla release docker image [\#670](https://github.com/aklivity/zilla/issues/670) ([jfallows](https://github.com/jfallows))
- Support `openapi` `http` response validation [\#684](https://github.com/aklivity/zilla/issues/684) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

-  Implement response validation in http client binding [\#732](https://github.com/aklivity/zilla/pull/732) ([attilakreiner](https://github.com/attilakreiner))
- Support  expression for primitive type in json schema [\#751](https://github.com/aklivity/zilla/pull/751) ([akrambek](https://github.com/akrambek))
- Support incubator features preview in zilla release docker image [\#753](https://github.com/aklivity/zilla/pull/753) ([akrambek](https://github.com/akrambek))
- Fix docker file path [\#756](https://github.com/aklivity/zilla/pull/756) ([akrambek](https://github.com/akrambek))
- Refactor resolvers to support configuration [\#758](https://github.com/aklivity/zilla/pull/758) ([jfallows](https://github.com/jfallows))
- update license exclude path to include both zpmw files [\#759](https://github.com/aklivity/zilla/pull/759) ([vordimous](https://github.com/vordimous))

## [0.9.65](https://github.com/aklivity/zilla/tree/0.9.65) (2024-01-17)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.64...0.9.65)

**Implemented enhancements:**

- Handle data fragmentation for MQTT binding [\#282](https://github.com/aklivity/zilla/issues/282) ([bmaidics](https://github.com/bmaidics))
- Add the option to route by `port` in the `tls` binding [\#564](https://github.com/aklivity/zilla/issues/564) ([vordimous](https://github.com/vordimous))
- Support MQTT fragmented messages [\#651](https://github.com/aklivity/zilla/pull/651) ([bmaidics](https://github.com/bmaidics))
- Add `sse`, `ws`, `fs` extension parsing to `dump` command [\#660](https://github.com/aklivity/zilla/pull/660) ([attilakreiner](https://github.com/attilakreiner))
- separating publish streams based on qos [\#726](https://github.com/aklivity/zilla/pull/726) ([bmaidics](https://github.com/bmaidics))

**Fixed bugs:**

- http2.network.ConnectionManagementIT.serverSent100kMessage test fails sporadically due to race [\#134](https://github.com/aklivity/zilla/issues/134) ([akrambek](https://github.com/akrambek))
- Mqtt session takeover is not working when the second client connects to the same Zilla instance [\#620](https://github.com/aklivity/zilla/issues/620) ([bmaidics](https://github.com/bmaidics))
- Handle large message in grpc binding [\#648](https://github.com/aklivity/zilla/issues/648) ([akrambek](https://github.com/akrambek))
- Kafka Merge is getting stall because of intermediate partition offset state [\#666](https://github.com/aklivity/zilla/issues/666) ([akrambek](https://github.com/akrambek))
- connection pool stops handling signals after while causing mqtt client to hang [\#667](https://github.com/aklivity/zilla/issues/667) ([akrambek](https://github.com/akrambek))
- Send disconnect even without mqtt reset extension [\#689](https://github.com/aklivity/zilla/pull/689) ([bmaidics](https://github.com/bmaidics))
- Optimize memory allocation for mqtt-kafka offset tracking [\#694](https://github.com/aklivity/zilla/pull/694) ([bmaidics](https://github.com/bmaidics))
- Fix tcp flow control issue [\#704](https://github.com/aklivity/zilla/pull/704) ([bmaidics](https://github.com/bmaidics))
- Http1 server not progressing after reaching full buffer slot size [\#715](https://github.com/aklivity/zilla/issues/715) ([akrambek](https://github.com/akrambek))

**Closed issues:**

- Simplify kafka client bootstrap server names and ports config [\#619](https://github.com/aklivity/zilla/issues/619) ([jfallows](https://github.com/jfallows))
- Prototype composite binding support with nested namespaces [\#685](https://github.com/aklivity/zilla/issues/685) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Bump org.eclipse:yasson from 2.0.3 to 3.0.3 [\#346](https://github.com/aklivity/zilla/pull/346) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump com.github.biboudis:jmh-profilers from 0.1.3 to 0.1.4 [\#385](https://github.com/aklivity/zilla/pull/385) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.slf4j:slf4j-simple from 1.7.21 to 2.0.9 [\#392](https://github.com/aklivity/zilla/pull/392) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump eclipse-temurin from 20-jdk to 21-jdk in /cloud/docker-image/src/main/docker/incubator [\#505](https://github.com/aklivity/zilla/pull/505) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump eclipse-temurin from 20-alpine to 21-alpine in /cloud/docker-image/src/main/docker/release [\#506](https://github.com/aklivity/zilla/pull/506) ([dependabot[bot]](https://github.com/apps/dependabot))
- Feature/tls ports [\#591](https://github.com/aklivity/zilla/pull/591) ([lukefallows](https://github.com/lukefallows))
- Handle large message in grpc [\#649](https://github.com/aklivity/zilla/pull/649) ([akrambek](https://github.com/akrambek))
- Release kafka connection pool budget [\#659](https://github.com/aklivity/zilla/pull/659) ([akrambek](https://github.com/akrambek))
- Update latest and stable offset if it was in stabilizing state [\#661](https://github.com/aklivity/zilla/pull/661) ([akrambek](https://github.com/akrambek))
- Bump org.hamcrest:hamcrest-library from 1.3 to 2.2 [\#663](https://github.com/aklivity/zilla/pull/663) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.slf4j:slf4j-api from 1.7.36 to 2.0.10 [\#664](https://github.com/aklivity/zilla/pull/664) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.mockito:mockito-core from 5.3.1 to 5.8.0 [\#665](https://github.com/aklivity/zilla/pull/665) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump com.guicedee.services:commons-collections4 from 1.1.0.7 to 1.2.2.1 [\#672](https://github.com/aklivity/zilla/pull/672) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump jmh.version from 1.12 to 1.37 [\#673](https://github.com/aklivity/zilla/pull/673) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump jakarta.json:jakarta.json-api from 2.0.1 to 2.1.3 [\#674](https://github.com/aklivity/zilla/pull/674) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump junit.version from 5.8.2 to 5.10.1 [\#686](https://github.com/aklivity/zilla/pull/686) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump commons-cli:commons-cli from 1.3.1 to 1.6.0 [\#687](https://github.com/aklivity/zilla/pull/687) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.moditect:moditect-maven-plugin from 1.0.0.Final to 1.1.0 [\#688](https://github.com/aklivity/zilla/pull/688) ([dependabot[bot]](https://github.com/apps/dependabot))
- Remove wrong state assignment in the group cache [\#692](https://github.com/aklivity/zilla/pull/692) ([akrambek](https://github.com/akrambek))
- Reject stream if deferred is not set for the fragmented message [\#693](https://github.com/aklivity/zilla/pull/693) ([akrambek](https://github.com/akrambek))
- Add mqtt extension parsing to dump command [\#695](https://github.com/aklivity/zilla/pull/695) ([attilakreiner](https://github.com/attilakreiner))
- Reset back initial max once ack is fully caught up with seq [\#696](https://github.com/aklivity/zilla/pull/696) ([akrambek](https://github.com/akrambek))
- Refactor dispatch agent [\#699](https://github.com/aklivity/zilla/pull/699) ([jfallows](https://github.com/jfallows))
- Unnecessary deferred value causes the connection to stall [\#700](https://github.com/aklivity/zilla/pull/700) ([akrambek](https://github.com/akrambek))
- Bump org.jacoco:jacoco-maven-plugin from 0.8.10 to 0.8.11 [\#701](https://github.com/aklivity/zilla/pull/701) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.codehaus.mojo:exec-maven-plugin from 3.1.0 to 3.1.1 [\#703](https://github.com/aklivity/zilla/pull/703) ([dependabot[bot]](https://github.com/apps/dependabot))
- Add kafka extension parsing to dump command [\#706](https://github.com/aklivity/zilla/pull/706) ([attilakreiner](https://github.com/attilakreiner))
- Align tcp net read window [\#709](https://github.com/aklivity/zilla/pull/709) ([jfallows](https://github.com/jfallows))
- Simplify kafka client bootstrap server names and ports config [\#710](https://github.com/aklivity/zilla/pull/710) ([akrambek](https://github.com/akrambek))
- Bump org.apache.maven.plugins:maven-compiler-plugin from 3.11.0 to 3.12.1 [\#711](https://github.com/aklivity/zilla/pull/711) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.maven:maven from 3.9.4 to 3.9.6 [\#712](https://github.com/aklivity/zilla/pull/712) ([dependabot[bot]](https://github.com/apps/dependabot))
- Http1 server not progressing after reaching full buffer slot size [\#714](https://github.com/aklivity/zilla/pull/714) ([akrambek](https://github.com/akrambek))
- Bump byteman.version from 4.0.21 to 4.0.22 [\#717](https://github.com/aklivity/zilla/pull/717) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump com.fasterxml.jackson.dataformat:jackson-dataformat-yaml from 2.15.2 to 2.16.1 [\#718](https://github.com/aklivity/zilla/pull/718) ([dependabot[bot]](https://github.com/apps/dependabot))
- Ignore line length check for import and package statements [\#720](https://github.com/aklivity/zilla/pull/720) ([jfallows](https://github.com/jfallows))
- Suppress checkstyle for generated sources [\#721](https://github.com/aklivity/zilla/pull/721) ([jfallows](https://github.com/jfallows))
- Add amqp extension parsing to dump command [\#723](https://github.com/aklivity/zilla/pull/723) ([attilakreiner](https://github.com/attilakreiner))
- Support composite binding config [\#737](https://github.com/aklivity/zilla/pull/737) ([jfallows](https://github.com/jfallows))
- Bump ubuntu from jammy-20231128 to jammy-20240111 in /cloud/docker-image/src/main/docker/release [\#746](https://github.com/aklivity/zilla/pull/746) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20231128 to jammy-20240111 in /cloud/docker-image/src/main/docker/incubator [\#747](https://github.com/aklivity/zilla/pull/747) ([dependabot[bot]](https://github.com/apps/dependabot))

## [0.9.64](https://github.com/aklivity/zilla/tree/0.9.64) (2023-12-25)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.63...0.9.64)

**Merged pull requests:**

- Move everything except fetch and produce to use connection pool [\#656](https://github.com/aklivity/zilla/pull/656) ([akrambek](https://github.com/akrambek))
- MQTT topic sharding [\#657](https://github.com/aklivity/zilla/pull/657) ([jfallows](https://github.com/jfallows))

## [0.9.63](https://github.com/aklivity/zilla/tree/0.9.63) (2023-12-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.62...0.9.63)

**Implemented enhancements:**

- Improve server sent DISCONNECT reasonCodes [\#634](https://github.com/aklivity/zilla/pull/634) ([bmaidics](https://github.com/bmaidics))
- Implement mqtt message expiry [\#640](https://github.com/aklivity/zilla/pull/640) ([bmaidics](https://github.com/bmaidics))
- Add end-to-end testing for the `dump` command [\#646](https://github.com/aklivity/zilla/pull/646) ([attilakreiner](https://github.com/attilakreiner))
- Add grpc extension parsing to the dump command [\#652](https://github.com/aklivity/zilla/pull/652) ([attilakreiner](https://github.com/attilakreiner))

**Fixed bugs:**

- Mqtt-kakfa will message bugfixes [\#644](https://github.com/aklivity/zilla/pull/644) ([bmaidics](https://github.com/bmaidics))
- OffsetFetch Request should connect to the coordinator instead of a random member of cluster [\#653](https://github.com/aklivity/zilla/issues/653) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Bump ubuntu from jammy-20230916 to jammy-20231128 in /cloud/docker-image/src/main/docker/release [\#607](https://github.com/aklivity/zilla/pull/607) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump ubuntu from jammy-20230916 to jammy-20231128 in /cloud/docker-image/src/main/docker/incubator [\#608](https://github.com/aklivity/zilla/pull/608) ([dependabot[bot]](https://github.com/apps/dependabot))
- Add jumbograms and proxy extension parsing to dump command [\#635](https://github.com/aklivity/zilla/pull/635) ([attilakreiner](https://github.com/attilakreiner))
- Json schema errors [\#638](https://github.com/aklivity/zilla/pull/638) ([vordimous](https://github.com/vordimous))
- Fix `java.util.MissingFormatArgumentException` when using Kafka debugging. [\#639](https://github.com/aklivity/zilla/pull/639) ([voutilad](https://github.com/voutilad))
- Bump github/codeql-action from 2 to 3 [\#643](https://github.com/aklivity/zilla/pull/643) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/upload-artifact from 3 to 4 [\#645](https://github.com/aklivity/zilla/pull/645) ([dependabot[bot]](https://github.com/apps/dependabot))
- OffsetFetch Request should connect to the coordinator instead of a random member of cluster  [\#654](https://github.com/aklivity/zilla/pull/654) ([akrambek](https://github.com/akrambek))
- Fix static field [\#655](https://github.com/aklivity/zilla/pull/655) ([akrambek](https://github.com/akrambek))

## [0.9.62](https://github.com/aklivity/zilla/tree/0.9.62) (2023-12-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.61...0.9.62)

**Merged pull requests:**

- Bump alpine from 3.18.5 to 3.19.0 in /cloud/docker-image/src/main/docker/release [\#626](https://github.com/aklivity/zilla/pull/626) ([dependabot[bot]](https://github.com/apps/dependabot))
- Zpm install instrument [\#632](https://github.com/aklivity/zilla/pull/632) ([jfallows](https://github.com/jfallows))
- Support ability to connect to specific kafka cluster node hostname [\#633](https://github.com/aklivity/zilla/pull/633) ([akrambek](https://github.com/akrambek))
- Reinitiate initialId and replyId on  mqtt session reconnection [\#636](https://github.com/aklivity/zilla/pull/636) ([akrambek](https://github.com/akrambek))

## [0.9.61](https://github.com/aklivity/zilla/tree/0.9.61) (2023-12-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.60...0.9.61)

**Implemented enhancements:**

- Enhance inspection of internal streams [\#154](https://github.com/aklivity/zilla/issues/154) ([jfallows](https://github.com/jfallows))
- Kafka GRPC consumer Group Support [\#597](https://github.com/aklivity/zilla/issues/597) ([akrambek](https://github.com/akrambek))

**Fixed bugs:**

- WebSocket inbound `ping` frames are rejected [\#606](https://github.com/aklivity/zilla/issues/606) ([jfallows](https://github.com/jfallows))
- Follow kafka consumer protocol data structure for userdata parsing [\#617](https://github.com/aklivity/zilla/issues/617) ([akrambek](https://github.com/akrambek))
- Group Coordinator sasl scram doesn't have complete full handshake [\#624](https://github.com/aklivity/zilla/issues/624) ([akrambek](https://github.com/akrambek))
- Fix encoding error when no properties defined by the client [\#627](https://github.com/aklivity/zilla/pull/627) ([bmaidics](https://github.com/bmaidics))

**Closed issues:**

- MQTT client is disconnected and cannot reconnect after sending message [\#623](https://github.com/aklivity/zilla/issues/623) ([gavinheale](https://github.com/gavinheale))

**Merged pull requests:**

- Enhance inspection of internal streams [\#596](https://github.com/aklivity/zilla/pull/596) ([attilakreiner](https://github.com/attilakreiner))
- Kafka GRPC consumer Group Support [\#598](https://github.com/aklivity/zilla/pull/598) ([akrambek](https://github.com/akrambek))
- Follow kafka consumer protocol data structure for userdata parsing [\#618](https://github.com/aklivity/zilla/pull/618) ([akrambek](https://github.com/akrambek))
- Include kafka client id consistently in all kafka protocol encoders [\#621](https://github.com/aklivity/zilla/pull/621) ([jfallows](https://github.com/jfallows))
- Fix handeling sasl scram error in group coordinator [\#622](https://github.com/aklivity/zilla/pull/622) ([akrambek](https://github.com/akrambek))
- Update kafka client group session timeout defaults [\#625](https://github.com/aklivity/zilla/pull/625) ([jfallows](https://github.com/jfallows))
- Split qos0 and qos12 publish streams, add ISR [\#628](https://github.com/aklivity/zilla/pull/628) ([bmaidics](https://github.com/bmaidics))
- WebSocket inbound ping frames support [\#629](https://github.com/aklivity/zilla/pull/629) ([akrambek](https://github.com/akrambek))

## [0.9.60](https://github.com/aklivity/zilla/tree/0.9.60) (2023-12-04)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.59...0.9.60)

**Implemented enhancements:**

- Generate `http` server request `validators` from `OpenAPI` specification [\#459](https://github.com/aklivity/zilla/issues/459) ([jfallows](https://github.com/jfallows))
- MQTT 3.1.1 implementation [\#582](https://github.com/aklivity/zilla/pull/582) ([bmaidics](https://github.com/bmaidics))
- Consumer group message acknowledgement support [\#588](https://github.com/aklivity/zilla/issues/588) ([akrambek](https://github.com/akrambek))
- Include metadata in merge reply begin ex [\#601](https://github.com/aklivity/zilla/issues/601) ([akrambek](https://github.com/akrambek))
- MQTT subscribe QoS 1 as stateful Kafka fetch with `consumerId` for message delivery retry [\#602](https://github.com/aklivity/zilla/issues/602) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- java.lang.IllegalStateException: missing file for budgets : /var/run/zilla/budgets127 [\#578](https://github.com/aklivity/zilla/issues/578) ([vordimous](https://github.com/vordimous))
- Offset commit request should have next offset instead of consumer message offset [\#592](https://github.com/aklivity/zilla/issues/592) ([akrambek](https://github.com/akrambek))
- the `tls` binding throws NPE if there are no `options` defined [\#612](https://github.com/aklivity/zilla/issues/612) ([vordimous](https://github.com/vordimous))

**Closed issues:**

- `prometheus` schema Port and `tcp` schema Port have different validation [\#569](https://github.com/aklivity/zilla/issues/569) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Include data payload as hex in the output of log command [\#523](https://github.com/aklivity/zilla/pull/523) ([attilakreiner](https://github.com/attilakreiner))
- Consumer group message acknowledgement support [\#538](https://github.com/aklivity/zilla/pull/538) ([akrambek](https://github.com/akrambek))
- MQTT 3.1.1 support - specs [\#570](https://github.com/aklivity/zilla/pull/570) ([bmaidics](https://github.com/bmaidics))
- Fix mergedReplyBudgetId [\#579](https://github.com/aklivity/zilla/pull/579) ([attilakreiner](https://github.com/attilakreiner))
- Include validation in the `openapi.http.proxy` generator [\#586](https://github.com/aklivity/zilla/pull/586) ([attilakreiner](https://github.com/attilakreiner))
- Fix prometheus exporter schema [\#587](https://github.com/aklivity/zilla/pull/587) ([attilakreiner](https://github.com/attilakreiner))
- Implement QoS 1 and QoS 2 [\#589](https://github.com/aklivity/zilla/pull/589) ([bmaidics](https://github.com/bmaidics))
- Offset commit fixes [\#593](https://github.com/aklivity/zilla/pull/593) ([akrambek](https://github.com/akrambek))
- Bump actions/setup-java from 3 to 4 [\#594](https://github.com/aklivity/zilla/pull/594) ([dependabot[bot]](https://github.com/apps/dependabot))
- Update Helm chart Zilla description [\#595](https://github.com/aklivity/zilla/pull/595) ([vordimous](https://github.com/vordimous))
- Include metadata and partitionOffset into merge reply begin [\#599](https://github.com/aklivity/zilla/pull/599) ([akrambek](https://github.com/akrambek))
- Bump alpine from 3.18.4 to 3.18.5 in /cloud/docker-image/src/main/docker/release [\#600](https://github.com/aklivity/zilla/pull/600) ([dependabot[bot]](https://github.com/apps/dependabot))
- Fix mqtt-kakfa qos1,2 issues [\#609](https://github.com/aklivity/zilla/pull/609) ([bmaidics](https://github.com/bmaidics))
- Fix not closing retained stream [\#610](https://github.com/aklivity/zilla/pull/610) ([bmaidics](https://github.com/bmaidics))
- Tls binding options not required [\#611](https://github.com/aklivity/zilla/pull/611) ([jfallows](https://github.com/jfallows))
- Start from historical messages if no consumer offsets were committed [\#613](https://github.com/aklivity/zilla/pull/613) ([akrambek](https://github.com/akrambek))
- Fix qos12 [\#614](https://github.com/aklivity/zilla/pull/614) ([bmaidics](https://github.com/bmaidics))
- Wait for replyFlush at commit before closing retained stream [\#615](https://github.com/aklivity/zilla/pull/615) ([bmaidics](https://github.com/bmaidics))
- Fix typo [\#616](https://github.com/aklivity/zilla/pull/616) ([bmaidics](https://github.com/bmaidics))

## [0.9.59](https://github.com/aklivity/zilla/tree/0.9.59) (2023-11-21)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.58...0.9.59)

**Implemented enhancements:**

- Generate `http` server request `validators` from `AsyncAPI` specification [\#460](https://github.com/aklivity/zilla/issues/460) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- MQTT topic routing doesn't correctly reject pub/sub requests [\#572](https://github.com/aklivity/zilla/issues/572) ([vordimous](https://github.com/vordimous))
- Fix MQTT topic routing doesn't correctly reject pub/sub requests [\#573](https://github.com/aklivity/zilla/pull/573) ([bmaidics](https://github.com/bmaidics))
- Fix producing empty message to retained topic [\#577](https://github.com/aklivity/zilla/pull/577) ([bmaidics](https://github.com/bmaidics))

**Closed issues:**

- Empty messages on `retained` topic for all MQTT messages [\#575](https://github.com/aklivity/zilla/issues/575) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Include validation in the `asyncapi.http.proxy` generator [\#574](https://github.com/aklivity/zilla/pull/574) ([attilakreiner](https://github.com/attilakreiner))
- Fix json validator to also accept arrays [\#576](https://github.com/aklivity/zilla/pull/576) ([attilakreiner](https://github.com/attilakreiner))
- Consumer group session timeout defaults [\#584](https://github.com/aklivity/zilla/pull/584) ([jfallows](https://github.com/jfallows))

## [0.9.58](https://github.com/aklivity/zilla/tree/0.9.58) (2023-11-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.57...0.9.58)

**Fixed bugs:**

- \[MQTT-Kafka\] Exception runtime.binding.mqtt.kafka.internal.types.MqttExpirySignalFW.wrap\(MqttExpirySignalFW.java:45\) [\#563](https://github.com/aklivity/zilla/issues/563) ([akrambek](https://github.com/akrambek))
- Fix IndexOutOfBoundsException when receiving expiry signal [\#567](https://github.com/aklivity/zilla/pull/567) ([bmaidics](https://github.com/bmaidics))

**Merged pull requests:**

- Fix flow conrol bug + indexoutofbound exception [\#568](https://github.com/aklivity/zilla/pull/568) ([bmaidics](https://github.com/bmaidics))
- Integrate http binding with validators [\#571](https://github.com/aklivity/zilla/pull/571) ([attilakreiner](https://github.com/attilakreiner))

## [0.9.57](https://github.com/aklivity/zilla/tree/0.9.57) (2023-11-03)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.56...0.9.57)

**Fixed bugs:**

- `http-kafka` fetch binding returns malformed JSON when the payload is large  [\#528](https://github.com/aklivity/zilla/issues/528) ([vordimous](https://github.com/vordimous))
- \[Connection Pool\] Signaling can trigger exception [\#557](https://github.com/aklivity/zilla/issues/557) ([akrambek](https://github.com/akrambek))
- Gracefully handle out of slot exception in kafka cache client produce [\#558](https://github.com/aklivity/zilla/issues/558) ([akrambek](https://github.com/akrambek))
- \[Connection Pool\] binding.kafka.internal.stream.KafkaClientConnectionPool$KafkaClientConnection.doConnectionWindow\(KafkaClientConnectionPool.java:1318\) [\#565](https://github.com/aklivity/zilla/issues/565) ([akrambek](https://github.com/akrambek))

**Closed issues:**

- Feature: Adding contributors section to the README.md file. [\#545](https://github.com/aklivity/zilla/issues/545) ([Kalyanimhala](https://github.com/Kalyanimhala))

**Merged pull requests:**

- Fix: Added Contribution Section to Readme [\#550](https://github.com/aklivity/zilla/pull/550) ([Kalyanimhala](https://github.com/Kalyanimhala))
- Added Contributors section in readme [\#553](https://github.com/aklivity/zilla/pull/553) ([DhanushNehru](https://github.com/DhanushNehru))
- Handle fragmentation in HttpFetchManyProxy [\#556](https://github.com/aklivity/zilla/pull/556) ([akrambek](https://github.com/akrambek))
- Better handling negative  edge cases in the connection pool [\#560](https://github.com/aklivity/zilla/pull/560) ([akrambek](https://github.com/akrambek))
- Gracefully handle out of slot exception in kafka client produce [\#561](https://github.com/aklivity/zilla/pull/561) ([akrambek](https://github.com/akrambek))
- Fix bootstrap test [\#562](https://github.com/aklivity/zilla/pull/562) ([bmaidics](https://github.com/bmaidics))
- Ignore removing ack before receiving complete response even if the stream reply is closed [\#566](https://github.com/aklivity/zilla/pull/566) ([akrambek](https://github.com/akrambek))

## [0.9.56](https://github.com/aklivity/zilla/tree/0.9.56) (2023-10-31)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.55...0.9.56)

**Implemented enhancements:**

- Distribute MQTT topic space across different Kafka topics [\#426](https://github.com/aklivity/zilla/issues/426) ([jfallows](https://github.com/jfallows))
- Support `extraEnv` in helm chart [\#520](https://github.com/aklivity/zilla/issues/520) ([attilakreiner](https://github.com/attilakreiner))

**Fixed bugs:**

- Unable to write to streams buffer under bidi-stream [\#368](https://github.com/aklivity/zilla/issues/368) ([sneakstarberry](https://github.com/sneakstarberry))
- Fix flow control bug in mqtt-kakfa publish [\#524](https://github.com/aklivity/zilla/pull/524) ([bmaidics](https://github.com/bmaidics))
- Sporadic github action build failures [\#526](https://github.com/aklivity/zilla/issues/526) ([akrambek](https://github.com/akrambek))
- MQTT client connections cause errors/crashes [\#527](https://github.com/aklivity/zilla/issues/527) ([vordimous](https://github.com/vordimous))
- \[Consumer Group\] Race  condition while joining simultaneously to the same group id [\#542](https://github.com/aklivity/zilla/issues/542) ([akrambek](https://github.com/akrambek))
- Unexpected flush causes NPE in connection pool [\#546](https://github.com/aklivity/zilla/issues/546) ([akrambek](https://github.com/akrambek))
- BudgetDebitor fails to claim budget after sometime [\#548](https://github.com/aklivity/zilla/issues/548) ([akrambek](https://github.com/akrambek))
- Etag header field name MUST be converted to lowercase prior to their encoding in HTTP/2 [\#551](https://github.com/aklivity/zilla/issues/551) ([akrambek](https://github.com/akrambek))

**Closed issues:**

- gRPC method call doesn't respond when status code is not OK [\#504](https://github.com/aklivity/zilla/issues/504) ([fgarciamacias](https://github.com/fgarciamacias))

**Merged pull requests:**

- Mqtt topic space [\#493](https://github.com/aklivity/zilla/pull/493) ([bmaidics](https://github.com/bmaidics))
- Client topic space [\#507](https://github.com/aklivity/zilla/pull/507) ([bmaidics](https://github.com/bmaidics))
- Add extraEnv to Deployment in the helm chart [\#511](https://github.com/aklivity/zilla/pull/511) ([attilakreiner](https://github.com/attilakreiner))
- Propagate gRPC status code when not ok [\#519](https://github.com/aklivity/zilla/pull/519) ([jfallows](https://github.com/jfallows))
- Sporadic github action build failure fix [\#522](https://github.com/aklivity/zilla/pull/522) ([akrambek](https://github.com/akrambek))
- Fixed a typo in README.md [\#529](https://github.com/aklivity/zilla/pull/529) ([saakshii12](https://github.com/saakshii12))
- fix typos in README.md [\#532](https://github.com/aklivity/zilla/pull/532) ([shresthasurav](https://github.com/shresthasurav))
- Fix dump command to truncate output file if exists [\#534](https://github.com/aklivity/zilla/pull/534) ([attilakreiner](https://github.com/attilakreiner))
- Adjust padding for larger message header and don't include partial data while computing crc32c  [\#536](https://github.com/aklivity/zilla/pull/536) ([akrambek](https://github.com/akrambek))
- Create an appropriate buffer with the size that accommodates signal frame payload [\#537](https://github.com/aklivity/zilla/pull/537) ([akrambek](https://github.com/akrambek))
- Add "Back to Top" in Readme.md [\#539](https://github.com/aklivity/zilla/pull/539) ([PrajwalGraj](https://github.com/PrajwalGraj))
- Retry sync group request if there is inflight request [\#543](https://github.com/aklivity/zilla/pull/543) ([akrambek](https://github.com/akrambek))
- Use coordinator member list to check if the heartbeat is allowed [\#547](https://github.com/aklivity/zilla/pull/547) ([akrambek](https://github.com/akrambek))
- Don't send window before connection budgetId is assigned [\#549](https://github.com/aklivity/zilla/pull/549) ([akrambek](https://github.com/akrambek))
- Etag header field name MUST be converted to lowercase prior to their encoding in HTTP/2 [\#552](https://github.com/aklivity/zilla/pull/552) ([akrambek](https://github.com/akrambek))
- Fix mqtt connect decoding bug when remainingLenght.size > 1 [\#554](https://github.com/aklivity/zilla/pull/554) ([bmaidics](https://github.com/bmaidics))

## [0.9.55](https://github.com/aklivity/zilla/tree/0.9.55) (2023-10-11)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.54...0.9.55)

**Implemented enhancements:**

- Use 1-1 helm chart versioning strategy [\#487](https://github.com/aklivity/zilla/issues/487) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Connection pool flowcontrol can trigger exception [\#482](https://github.com/aklivity/zilla/issues/482) ([akrambek](https://github.com/akrambek))
- Not cleaning up group stream on group leave response. [\#491](https://github.com/aklivity/zilla/issues/491) ([akrambek](https://github.com/akrambek))
- Group stream with same group id may get hang [\#500](https://github.com/aklivity/zilla/issues/500) ([akrambek](https://github.com/akrambek))
- 0 for no mqtt session expiry should be mapped to max value for the group stream [\#501](https://github.com/aklivity/zilla/issues/501) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Feature/m1 docker build support [\#376](https://github.com/aklivity/zilla/pull/376) ([vordimous](https://github.com/vordimous))
- Schema Config Update [\#481](https://github.com/aklivity/zilla/pull/481) ([ankitk-me](https://github.com/ankitk-me))
- Fix publish timeout bug, increase default timeout [\#483](https://github.com/aklivity/zilla/pull/483) ([bmaidics](https://github.com/bmaidics))
- Bump alpine from 3.18.3 to 3.18.4 in /cloud/docker-image/src/main/docker/release [\#484](https://github.com/aklivity/zilla/pull/484) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.avro:avro from 1.11.2 to 1.11.3 [\#486](https://github.com/aklivity/zilla/pull/486) ([dependabot[bot]](https://github.com/apps/dependabot))
- update helm configs so appVersion is used as the tag [\#489](https://github.com/aklivity/zilla/pull/489) ([vordimous](https://github.com/vordimous))
- Connection pool flowcontrol cleanup and minor bug fixes on group [\#490](https://github.com/aklivity/zilla/pull/490) ([akrambek](https://github.com/akrambek))
- Remove stream on group leave response [\#492](https://github.com/aklivity/zilla/pull/492) ([akrambek](https://github.com/akrambek))
- Better handle request with same group id [\#498](https://github.com/aklivity/zilla/pull/498) ([akrambek](https://github.com/akrambek))
- 0 for no mqtt session expiry should be mapped to max integer value for the group stream [\#502](https://github.com/aklivity/zilla/pull/502) ([akrambek](https://github.com/akrambek))

## [0.9.54](https://github.com/aklivity/zilla/tree/0.9.54) (2023-09-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.53...0.9.54)

**Implemented enhancements:**

- Design `zilla.yaml` configuration syntax for schema types [\#310](https://github.com/aklivity/zilla/issues/310) ([jfallows](https://github.com/jfallows))
- Enforce inbound type checking; `kafka cache produce client` [\#312](https://github.com/aklivity/zilla/issues/312) ([jfallows](https://github.com/jfallows))
- Integrate Schema Registry / Karapace [\#404](https://github.com/aklivity/zilla/issues/404) ([jfallows](https://github.com/jfallows))
- Support `inline` catalog for validators [\#453](https://github.com/aklivity/zilla/issues/453) ([jfallows](https://github.com/jfallows))
- Integrate `mqtt` binding with `validators` [\#456](https://github.com/aklivity/zilla/issues/456) ([jfallows](https://github.com/jfallows))
- Generate `mqtt` server publish `validators` from `AsyncAPI` specification [\#461](https://github.com/aklivity/zilla/issues/461) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Additional scenarios in connection pool cleanup can trigger exception [\#475](https://github.com/aklivity/zilla/issues/475) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- API abstraction for SchemaRegistry in Zilla [\#311](https://github.com/aklivity/zilla/pull/311) ([ankitk-me](https://github.com/ankitk-me))
- UTF16 Validation implementation [\#401](https://github.com/aklivity/zilla/pull/401) ([ankitk-me](https://github.com/ankitk-me))
- Schema registry Implementation [\#402](https://github.com/aklivity/zilla/pull/402) ([ankitk-me](https://github.com/ankitk-me))
- Schema registry docker build shaded [\#411](https://github.com/aklivity/zilla/pull/411) ([jfallows](https://github.com/jfallows))
- Schema syntax validation for validator config  [\#412](https://github.com/aklivity/zilla/pull/412) ([attilakreiner](https://github.com/attilakreiner))
- Move validators from binding-kafka to engine [\#415](https://github.com/aklivity/zilla/pull/415) ([attilakreiner](https://github.com/attilakreiner))
- Schema Registry and Kafka Produce Validator [\#434](https://github.com/aklivity/zilla/pull/434) ([ankitk-me](https://github.com/ankitk-me))
- Introduce validators in the http binding [\#435](https://github.com/aklivity/zilla/pull/435) ([attilakreiner](https://github.com/attilakreiner))
- Extract avro validator  [\#440](https://github.com/aklivity/zilla/pull/440) ([attilakreiner](https://github.com/attilakreiner))
- Inline Catalog [\#445](https://github.com/aklivity/zilla/pull/445) ([ankitk-me](https://github.com/ankitk-me))
- Cache support for Schema Registry [\#447](https://github.com/aklivity/zilla/pull/447) ([ankitk-me](https://github.com/ankitk-me))
- Mqtt validator implementation [\#452](https://github.com/aklivity/zilla/pull/452) ([bmaidics](https://github.com/bmaidics))
- Extract core validators [\#463](https://github.com/aklivity/zilla/pull/463) ([attilakreiner](https://github.com/attilakreiner))
- Json Validator [\#466](https://github.com/aklivity/zilla/pull/466) ([ankitk-me](https://github.com/ankitk-me))
- Include validators in the mqtt config generator [\#467](https://github.com/aklivity/zilla/pull/467) ([attilakreiner](https://github.com/attilakreiner))
- Avro validator module fix [\#470](https://github.com/aklivity/zilla/pull/470) ([ankitk-me](https://github.com/ankitk-me))
- Http request validators feature flag [\#472](https://github.com/aklivity/zilla/pull/472) ([jfallows](https://github.com/jfallows))
- Json Validator and Inline Schema fix [\#473](https://github.com/aklivity/zilla/pull/473) ([ankitk-me](https://github.com/ankitk-me))
- Cleanup log statements [\#474](https://github.com/aklivity/zilla/pull/474) ([ankitk-me](https://github.com/ankitk-me))
- Remove streams only related to specific connection for additional scenarios [\#476](https://github.com/aklivity/zilla/pull/476) ([akrambek](https://github.com/akrambek))
- Refactor config command [\#477](https://github.com/aklivity/zilla/pull/477) ([jfallows](https://github.com/jfallows))
- Integrate inline catalog and json validator with mqtt binding [\#479](https://github.com/aklivity/zilla/pull/479) ([jfallows](https://github.com/jfallows))

## [0.9.53](https://github.com/aklivity/zilla/tree/0.9.53) (2023-09-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.52...0.9.53)

**Fixed bugs:**

- Connection cleanup can trigger exception  [\#468](https://github.com/aklivity/zilla/issues/468) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Release debitor on stream close and remove streams only related to specific connection [\#469](https://github.com/aklivity/zilla/pull/469) ([akrambek](https://github.com/akrambek))

## [0.9.52](https://github.com/aklivity/zilla/tree/0.9.52) (2023-09-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.51...0.9.52)

**Implemented enhancements:**

- Support `kafka` consumer groups [\#215](https://github.com/aklivity/zilla/issues/215) ([jfallows](https://github.com/jfallows))
- Generate `zilla.yaml` from `OpenAPI` specification\(s\) [\#254](https://github.com/aklivity/zilla/issues/254) ([jfallows](https://github.com/jfallows))
- Generate `zilla.yaml` from `AsyncAPI` specification [\#256](https://github.com/aklivity/zilla/issues/256) ([jfallows](https://github.com/jfallows))
- MQTT guard implementation [\#307](https://github.com/aklivity/zilla/pull/307) ([bmaidics](https://github.com/bmaidics))
- Connection pool for `kafka` binding `heartbeat` requests [\#462](https://github.com/aklivity/zilla/issues/462) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Index out of bounds exception with HTTP-Kafka proxy [\#293](https://github.com/aklivity/zilla/issues/293) ([vordimous](https://github.com/vordimous))
- `grpc` server binding sends incorrect `DATA` `flags` for fragmented messages [\#397](https://github.com/aklivity/zilla/issues/397) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Support Kafka consumer groups [\#262](https://github.com/aklivity/zilla/pull/262) ([akrambek](https://github.com/akrambek))
- Mqtt retained feature [\#290](https://github.com/aklivity/zilla/pull/290) ([bmaidics](https://github.com/bmaidics))
- Redirect on mqtt reset using server reference [\#303](https://github.com/aklivity/zilla/pull/303) ([bmaidics](https://github.com/bmaidics))
- Mqtt kafka options [\#304](https://github.com/aklivity/zilla/pull/304) ([bmaidics](https://github.com/bmaidics))
- Mqtt kafka sessions [\#318](https://github.com/aklivity/zilla/pull/318) ([bmaidics](https://github.com/bmaidics))
- Support local zpmw install [\#321](https://github.com/aklivity/zilla/pull/321) ([jfallows](https://github.com/jfallows))
- Ignore heartbeat if the handshake request hasn't completed yet [\#322](https://github.com/aklivity/zilla/pull/322) ([akrambek](https://github.com/akrambek))
- Support zilla.yaml config reader and writer [\#323](https://github.com/aklivity/zilla/pull/323) ([jfallows](https://github.com/jfallows))
- Generate zilla.yaml from an OpenAPI definition [\#324](https://github.com/aklivity/zilla/pull/324) ([attilakreiner](https://github.com/attilakreiner))
- Request-response mqtt-kafka [\#325](https://github.com/aklivity/zilla/pull/325) ([bmaidics](https://github.com/bmaidics))
- Include member count as part of group data ex [\#327](https://github.com/aklivity/zilla/pull/327) ([akrambek](https://github.com/akrambek))
- Default group session timeout  [\#328](https://github.com/aklivity/zilla/pull/328) ([akrambek](https://github.com/akrambek))
- Add hashKey support to merged stream [\#329](https://github.com/aklivity/zilla/pull/329) ([bmaidics](https://github.com/bmaidics))
- Config builders [\#330](https://github.com/aklivity/zilla/pull/330) ([jfallows](https://github.com/jfallows))
- Bump antlr4.version from 4.11.1 to 4.13.0 [\#331](https://github.com/aklivity/zilla/pull/331) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump byteman.version from 4.0.20 to 4.0.21 [\#332](https://github.com/aklivity/zilla/pull/332) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.maven.plugins:maven-source-plugin from 3.0.1 to 3.3.0 [\#333](https://github.com/aklivity/zilla/pull/333) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump com.mycila:license-maven-plugin from 4.1 to 4.2 [\#334](https://github.com/aklivity/zilla/pull/334) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.moditect:moditect-maven-plugin from 1.0.0.RC1 to 1.0.0.Final [\#335](https://github.com/aklivity/zilla/pull/335) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/cache from 2 to 3 [\#336](https://github.com/aklivity/zilla/pull/336) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/checkout from 2 to 3 [\#337](https://github.com/aklivity/zilla/pull/337) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump actions/setup-java from 1 to 3 [\#338](https://github.com/aklivity/zilla/pull/338) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.maven.plugins:maven-compiler-plugin from 3.8.0 to 3.11.0 [\#339](https://github.com/aklivity/zilla/pull/339) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump eclipse-temurin from 17-alpine to 20-alpine in /cloud/docker-image/src/main/docker/release [\#340](https://github.com/aklivity/zilla/pull/340) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump alpine from 3.18.2 to 3.18.3 in /cloud/docker-image/src/main/docker/incubator [\#341](https://github.com/aklivity/zilla/pull/341) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump eclipse-temurin from 17-alpine to 20-alpine in /cloud/docker-image/src/main/docker/incubator [\#342](https://github.com/aklivity/zilla/pull/342) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump alpine from 3.18.2 to 3.18.3 in /cloud/docker-image/src/main/docker/release [\#343](https://github.com/aklivity/zilla/pull/343) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.maven.plugin-tools:maven-plugin-annotations from 3.5 to 3.9.0 [\#344](https://github.com/aklivity/zilla/pull/344) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump io.kokuwa.maven:helm-maven-plugin from 6.6.0 to 6.10.0 [\#345](https://github.com/aklivity/zilla/pull/345) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.sonatype.plexus:plexus-sec-dispatcher from 1.3 to 1.4 [\#347](https://github.com/aklivity/zilla/pull/347) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump io.fabric8:docker-maven-plugin from 0.39.1 to 0.43.2 [\#348](https://github.com/aklivity/zilla/pull/348) ([dependabot[bot]](https://github.com/apps/dependabot))
- Metadata for group merged stream [\#349](https://github.com/aklivity/zilla/pull/349) ([akrambek](https://github.com/akrambek))
- Ignore CacheFetchIT.shouldFetchFilterSyncWithData [\#351](https://github.com/aklivity/zilla/pull/351) ([attilakreiner](https://github.com/attilakreiner))
- Include JDK 20 in build matrix [\#352](https://github.com/aklivity/zilla/pull/352) ([jfallows](https://github.com/jfallows))
- Bump com.squareup:javapoet from 1.9.0 to 1.13.0 [\#355](https://github.com/aklivity/zilla/pull/355) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.maven.plugins:maven-jar-plugin from 3.2.0 to 3.3.0 [\#357](https://github.com/aklivity/zilla/pull/357) ([dependabot[bot]](https://github.com/apps/dependabot))
- Support dynamic behavior injection in config builder fluent API [\#358](https://github.com/aklivity/zilla/pull/358) ([jfallows](https://github.com/jfallows))
- Merge consumer group metadata [\#359](https://github.com/aklivity/zilla/pull/359) ([akrambek](https://github.com/akrambek))
- Bump org.apache.maven:maven-core from 3.6.0 to 3.8.1 [\#361](https://github.com/aklivity/zilla/pull/361) ([dependabot[bot]](https://github.com/apps/dependabot))
- Sanitize zip entry path [\#362](https://github.com/aklivity/zilla/pull/362) ([jfallows](https://github.com/jfallows))
- Send will message as data frame + reject large packets [\#363](https://github.com/aklivity/zilla/pull/363) ([bmaidics](https://github.com/bmaidics))
- Bump junit:junit from 4.13.1 to 4.13.2 [\#365](https://github.com/aklivity/zilla/pull/365) ([dependabot[bot]](https://github.com/apps/dependabot))
- Bump org.apache.maven.plugins:maven-plugin-plugin from 3.5 to 3.9.0 [\#366](https://github.com/aklivity/zilla/pull/366) ([dependabot[bot]](https://github.com/apps/dependabot))
- Mqtt kafka will message delivery [\#367](https://github.com/aklivity/zilla/pull/367) ([bmaidics](https://github.com/bmaidics))
- Generate zilla.yaml from an AsyncAPI definition [\#369](https://github.com/aklivity/zilla/pull/369) ([attilakreiner](https://github.com/attilakreiner))
- Bump org.codehaus.mojo:exec-maven-plugin from 1.6.0 to 3.1.0 [\#370](https://github.com/aklivity/zilla/pull/370) ([dependabot[bot]](https://github.com/apps/dependabot))
- Support config builder for MQTT config [\#372](https://github.com/aklivity/zilla/pull/372) ([jfallows](https://github.com/jfallows))
- Support binding config builder exit [\#373](https://github.com/aklivity/zilla/pull/373) ([jfallows](https://github.com/jfallows))
- Review budget debitors [\#374](https://github.com/aklivity/zilla/pull/374) ([jfallows](https://github.com/jfallows))
- Generate zilla.yaml for asyncapi.mqtt.proxy from an AsyncAPI definition [\#375](https://github.com/aklivity/zilla/pull/375) ([attilakreiner](https://github.com/attilakreiner))
- Bump org.apache.ivy:ivy from 2.5.1 to 2.5.2 in /manager [\#377](https://github.com/aklivity/zilla/pull/377) ([dependabot[bot]](https://github.com/apps/dependabot))
- Mqtt kafka redirect [\#381](https://github.com/aklivity/zilla/pull/381) ([bmaidics](https://github.com/bmaidics))
- Support configuration property definitions for custom type... [\#382](https://github.com/aklivity/zilla/pull/382) ([jfallows](https://github.com/jfallows))
- Fix mqtt-kafka publish bug [\#383](https://github.com/aklivity/zilla/pull/383) ([bmaidics](https://github.com/bmaidics))
- Request data length is non-negative [\#386](https://github.com/aklivity/zilla/pull/386) ([jfallows](https://github.com/jfallows))
- Session expiry [\#387](https://github.com/aklivity/zilla/pull/387) ([bmaidics](https://github.com/bmaidics))
- Merged consumer group support [\#390](https://github.com/aklivity/zilla/pull/390) ([akrambek](https://github.com/akrambek))
- Bump actions/checkout from 3 to 4 [\#393](https://github.com/aklivity/zilla/pull/393) ([dependabot[bot]](https://github.com/apps/dependabot))
- Adapt to consumer group changes [\#394](https://github.com/aklivity/zilla/pull/394) ([bmaidics](https://github.com/bmaidics))
- Support build after local docker zpm install [\#396](https://github.com/aklivity/zilla/pull/396) ([jfallows](https://github.com/jfallows))
- Mqtt client implementation [\#398](https://github.com/aklivity/zilla/pull/398) ([bmaidics](https://github.com/bmaidics))
- Support consumer protocol [\#400](https://github.com/aklivity/zilla/pull/400) ([akrambek](https://github.com/akrambek))
- Remove unused extends OptionsConfig from non-options config classes [\#403](https://github.com/aklivity/zilla/pull/403) ([jfallows](https://github.com/jfallows))
- Consumer related bug fixes [\#405](https://github.com/aklivity/zilla/pull/405) ([akrambek](https://github.com/akrambek))
- Add test to validate merge produce rejection on wrong partition  [\#410](https://github.com/aklivity/zilla/pull/410) ([akrambek](https://github.com/akrambek))
- Fix consumer assignment causing decoding issue [\#414](https://github.com/aklivity/zilla/pull/414) ([akrambek](https://github.com/akrambek))
- Remove default kafka topic names [\#416](https://github.com/aklivity/zilla/pull/416) ([bmaidics](https://github.com/bmaidics))
- Don't end subscribe stream when unsubscribe, no subscription [\#418](https://github.com/aklivity/zilla/pull/418) ([bmaidics](https://github.com/bmaidics))
- Fix finding next partition id [\#419](https://github.com/aklivity/zilla/pull/419) ([akrambek](https://github.com/akrambek))
- Serverref change [\#422](https://github.com/aklivity/zilla/pull/422) ([bmaidics](https://github.com/bmaidics))
- Fix flow control bug [\#423](https://github.com/aklivity/zilla/pull/423) ([akrambek](https://github.com/akrambek))
- Buffer fragmented kafka session signal messages [\#424](https://github.com/aklivity/zilla/pull/424) ([bmaidics](https://github.com/bmaidics))
- Enhance mqtt binding configuration syntax [\#425](https://github.com/aklivity/zilla/pull/425) ([bmaidics](https://github.com/bmaidics))
- Fix known issues in group client [\#428](https://github.com/aklivity/zilla/pull/428) ([akrambek](https://github.com/akrambek))
- Fix flow control issue in kafka-grpc [\#430](https://github.com/aklivity/zilla/pull/430) ([akrambek](https://github.com/akrambek))
- Set init flag for data fragmentation in grpc [\#431](https://github.com/aklivity/zilla/pull/431) ([akrambek](https://github.com/akrambek))
- Add affinity to mqtt server and client binding [\#436](https://github.com/aklivity/zilla/pull/436) ([bmaidics](https://github.com/bmaidics))
- Connection pool for kafka group client [\#438](https://github.com/aklivity/zilla/pull/438) ([akrambek](https://github.com/akrambek))
- Mqtt subscription handling bugfix [\#439](https://github.com/aklivity/zilla/pull/439) ([bmaidics](https://github.com/bmaidics))
- Ensure socket channel has finished connecting before attempting to read [\#441](https://github.com/aklivity/zilla/pull/441) ([jfallows](https://github.com/jfallows))
- Remove unused engine configuration [\#442](https://github.com/aklivity/zilla/pull/442) ([jfallows](https://github.com/jfallows))
- Engine configuration worker capacity [\#443](https://github.com/aklivity/zilla/pull/443) ([jfallows](https://github.com/jfallows))
- Don't close group stream on cluster and describe streams closer [\#444](https://github.com/aklivity/zilla/pull/444) ([akrambek](https://github.com/akrambek))
- Adjust engine backoff strategy configuration [\#446](https://github.com/aklivity/zilla/pull/446) ([jfallows](https://github.com/jfallows))
- Do not include generated subcsriptionId [\#448](https://github.com/aklivity/zilla/pull/448) ([bmaidics](https://github.com/bmaidics))
- Rename config command to generate [\#449](https://github.com/aklivity/zilla/pull/449) ([attilakreiner](https://github.com/attilakreiner))
- Remove clientId from subscribeKey [\#450](https://github.com/aklivity/zilla/pull/450) ([bmaidics](https://github.com/bmaidics))
- Fix implicit subscribe no packetId reconnection [\#451](https://github.com/aklivity/zilla/pull/451) ([bmaidics](https://github.com/bmaidics))
- Mqtt client publish fix [\#464](https://github.com/aklivity/zilla/pull/464) ([bmaidics](https://github.com/bmaidics))

## [0.9.51](https://github.com/aklivity/zilla/tree/0.9.51) (2023-07-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.50...0.9.51)

**Implemented enhancements:**

- Enhance `tcp` binding to route by `port` [\#294](https://github.com/aklivity/zilla/issues/294) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Create OpenTelemetry exporter and refactor code [\#279](https://github.com/aklivity/zilla/pull/279) ([attilakreiner](https://github.com/attilakreiner))
- Support for tcp binding to route by port numbers [\#299](https://github.com/aklivity/zilla/pull/299) ([lukefallows](https://github.com/lukefallows))
- Readme overhaul [\#305](https://github.com/aklivity/zilla/pull/305) ([llukyanov](https://github.com/llukyanov))
- README Formatting and wording changes [\#306](https://github.com/aklivity/zilla/pull/306) ([vordimous](https://github.com/vordimous))
- Fix kafka cache cursor buffer copy [\#317](https://github.com/aklivity/zilla/pull/317) ([bmaidics](https://github.com/bmaidics))

## [0.9.50](https://github.com/aklivity/zilla/tree/0.9.50) (2023-07-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.49...0.9.50)

**Merged pull requests:**

- update Helm logo & details and clean up README [\#273](https://github.com/aklivity/zilla/pull/273) ([vordimous](https://github.com/vordimous))

## [0.9.49](https://github.com/aklivity/zilla/tree/0.9.49) (2023-06-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.48...0.9.49)

**Merged pull requests:**

- KafkaMerged acknowledge flush frame [\#258](https://github.com/aklivity/zilla/pull/258) ([bmaidics](https://github.com/bmaidics))
- Send kafka flush even if data frames were sent to notify client from HISTORICAL to LIVE transition [\#284](https://github.com/aklivity/zilla/pull/284) ([bmaidics](https://github.com/bmaidics))
- Eliminate zilla.json warning if file not present [\#286](https://github.com/aklivity/zilla/pull/286) ([jfallows](https://github.com/jfallows))
- Remove unnecessary cursor assignment [\#288](https://github.com/aklivity/zilla/pull/288) ([akrambek](https://github.com/akrambek))

## [0.9.48](https://github.com/aklivity/zilla/tree/0.9.48) (2023-06-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.47...0.9.48)

**Fixed bugs:**

- CacheFetchIT.shouldReceiveMessagesWithIsolationReadUncommittedWhenAborting fails only on GitHub Actions [\#236](https://github.com/aklivity/zilla/issues/236) ([jfallows](https://github.com/jfallows))
- CacheMergedIT.shouldFetchMergedMessagesWithIsolationReadCommitted fails only on GitHub Actions [\#239](https://github.com/aklivity/zilla/issues/239) ([jfallows](https://github.com/jfallows))

**Closed issues:**

- Null pointer when Headers are null [\#281](https://github.com/aklivity/zilla/issues/281) ([vordimous](https://github.com/vordimous))

**Merged pull requests:**

- Fix the requirements versions in helm chart readme [\#249](https://github.com/aklivity/zilla/pull/249) ([attilakreiner](https://github.com/attilakreiner))
- Update README.md [\#250](https://github.com/aklivity/zilla/pull/250) ([jfallows](https://github.com/jfallows))
- GitHub Actions fix [\#251](https://github.com/aklivity/zilla/pull/251) ([ankitk-me](https://github.com/ankitk-me))
- Cleanup obsolete load counters [\#253](https://github.com/aklivity/zilla/pull/253) ([attilakreiner](https://github.com/attilakreiner))
- CacheMergedIT.shouldFetchMergedMessagesWithIsolationReadCommitted fix [\#260](https://github.com/aklivity/zilla/pull/260) ([ankitk-me](https://github.com/ankitk-me))
- Implement counter value reader in EngineExtContext [\#261](https://github.com/aklivity/zilla/pull/261) ([attilakreiner](https://github.com/attilakreiner))
- Fix mqtt-kafka subscribe stream initial offset [\#270](https://github.com/aklivity/zilla/pull/270) ([bmaidics](https://github.com/bmaidics))
- Bump jose4j from 0.7.10 to 0.9.3 in /runtime/guard-jwt [\#271](https://github.com/aklivity/zilla/pull/271) ([dependabot[bot]](https://github.com/apps/dependabot))
- Allow Kafka merged stream to change fetch filters dynamically [\#272](https://github.com/aklivity/zilla/pull/272) ([bmaidics](https://github.com/bmaidics))
- Fix mqtt decoding bug [\#275](https://github.com/aklivity/zilla/pull/275) ([bmaidics](https://github.com/bmaidics))
- Include failsafe reports for failed builds [\#276](https://github.com/aklivity/zilla/pull/276) ([ankitk-me](https://github.com/ankitk-me))
- Fix bug with histograms in Prometheus exporter [\#278](https://github.com/aklivity/zilla/pull/278) ([attilakreiner](https://github.com/attilakreiner))
- Fix dependencies to run TcpServerBM from command line [\#280](https://github.com/aklivity/zilla/pull/280) ([akrambek](https://github.com/akrambek))
- Fix message fragmentation in sse-kafka and flow control in kafka merge [\#283](https://github.com/aklivity/zilla/pull/283) ([akrambek](https://github.com/akrambek))

## [0.9.47](https://github.com/aklivity/zilla/tree/0.9.47) (2023-05-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.45...0.9.47)

**Merged pull requests:**

- Update README.md of helm-chart [\#248](https://github.com/aklivity/zilla/pull/248) ([attilakreiner](https://github.com/attilakreiner))

## [0.9.45](https://github.com/aklivity/zilla/tree/0.9.45) (2023-05-14)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.44...0.9.45)

**Implemented enhancements:**

- Generic helm chart [\#242](https://github.com/aklivity/zilla/issues/242) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Generic helm chart [\#230](https://github.com/aklivity/zilla/pull/230) ([attilakreiner](https://github.com/attilakreiner))

## [0.9.44](https://github.com/aklivity/zilla/tree/0.9.44) (2023-05-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.43...0.9.44)

**Implemented enhancements:**

- Design observable metrics configuration syntax [\#100](https://github.com/aklivity/zilla/issues/100) ([jfallows](https://github.com/jfallows))
- Migrate implicit stream open, close, error, bytes metrics to explicit configuration syntax [\#109](https://github.com/aklivity/zilla/issues/109) ([jfallows](https://github.com/jfallows))
- Provide zilla metrics command to report current values locally [\#110](https://github.com/aklivity/zilla/issues/110) ([jfallows](https://github.com/jfallows))
- Support additional http specific metrics [\#111](https://github.com/aklivity/zilla/issues/111) ([jfallows](https://github.com/jfallows))
- Minimize on-stack performance overhead of metrics recording [\#213](https://github.com/aklivity/zilla/issues/213) ([jfallows](https://github.com/jfallows))
- Remove `zilla load` now that we have `zilla metrics` instead [\#214](https://github.com/aklivity/zilla/issues/214) ([jfallows](https://github.com/jfallows))
- Simplify `zilla.yaml` errors on invalid input [\#222](https://github.com/aklivity/zilla/issues/222) ([jfallows](https://github.com/jfallows))
- Support additional grpc specific metrics [\#233](https://github.com/aklivity/zilla/issues/233) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Metrics schema, extensibility, storage and command line support [\#173](https://github.com/aklivity/zilla/pull/173) ([attilakreiner](https://github.com/attilakreiner))
- mqtt binding specs [\#191](https://github.com/aklivity/zilla/pull/191) ([bmaidics](https://github.com/bmaidics))
- Mqtt binding implementation [\#201](https://github.com/aklivity/zilla/pull/201) ([bmaidics](https://github.com/bmaidics))
- Engine support to exporters [\#202](https://github.com/aklivity/zilla/pull/202) ([attilakreiner](https://github.com/attilakreiner))
- Prometheus Exporter [\#203](https://github.com/aklivity/zilla/pull/203) ([attilakreiner](https://github.com/attilakreiner))
-  Fix metrics command, find layout files in the engine dir [\#204](https://github.com/aklivity/zilla/pull/204) ([attilakreiner](https://github.com/attilakreiner))
- Minimize performance overhead for metric collection [\#217](https://github.com/aklivity/zilla/pull/217) ([attilakreiner](https://github.com/attilakreiner))
- Remove zilla load command [\#223](https://github.com/aklivity/zilla/pull/223) ([attilakreiner](https://github.com/attilakreiner))
- Introducing Stream Direction to Optimize Metric Collection [\#224](https://github.com/aklivity/zilla/pull/224) ([attilakreiner](https://github.com/attilakreiner))
- Add http.active.requests and http.duration metrics [\#227](https://github.com/aklivity/zilla/pull/227) ([attilakreiner](https://github.com/attilakreiner))
- Mqtt-kafka binding implementation [\#235](https://github.com/aklivity/zilla/pull/235) ([bmaidics](https://github.com/bmaidics))
- Introduce grpc metrics [\#241](https://github.com/aklivity/zilla/pull/241) ([attilakreiner](https://github.com/attilakreiner))
- Fix grpc last message id decoding [\#243](https://github.com/aklivity/zilla/pull/243) ([akrambek](https://github.com/akrambek))
- telemetry metrics feature baseline [\#244](https://github.com/aklivity/zilla/pull/244) ([jfallows](https://github.com/jfallows))
- Simplify zilla yaml errors [\#245](https://github.com/aklivity/zilla/pull/245) ([jfallows](https://github.com/jfallows))
- Readme Updates [\#247](https://github.com/aklivity/zilla/pull/247) ([llukyanov](https://github.com/llukyanov))

## [0.9.43](https://github.com/aklivity/zilla/tree/0.9.43) (2023-05-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.42...0.9.43)

**Implemented enhancements:**

- Simplify configuration for JWT identity provider signing keys [\#68](https://github.com/aklivity/zilla/issues/68) ([jfallows](https://github.com/jfallows))
- Enhance idempotency support for HTTP-Kafka binding [\#113](https://github.com/aklivity/zilla/issues/113) ([jfallows](https://github.com/jfallows))
- Support dynamic `zilla` configuration via `https` [\#139](https://github.com/aklivity/zilla/issues/139) ([jfallows](https://github.com/jfallows))
- When starting up in verbose mode make sure there is a newline after printing the config [\#157](https://github.com/aklivity/zilla/issues/157) ([attilakreiner](https://github.com/attilakreiner))
- Convert zilla spec config .json files to .yaml extension and syntax [\#164](https://github.com/aklivity/zilla/issues/164) ([jfallows](https://github.com/jfallows))
- Enhance kafka binding to notify transition from historical to live messages [\#172](https://github.com/aklivity/zilla/issues/172) ([jfallows](https://github.com/jfallows))
- Refactor core.idl with originId and routedId [\#195](https://github.com/aklivity/zilla/pull/195) ([jfallows](https://github.com/jfallows))
- Support `eager` evaluation of all `kafka` filters and indicate which filters matched [\#209](https://github.com/aklivity/zilla/issues/209) ([jfallows](https://github.com/jfallows))
- Enhance `grpc` related binding configuration [\#226](https://github.com/aklivity/zilla/issues/226) ([jfallows](https://github.com/jfallows))
- Support gRPC proxying [\#171](https://github.com/aklivity/zilla/issues/171) ([jfallows](https://github.com/jfallows))
- Support gRPC Kafka mapping [\#184](https://github.com/aklivity/zilla/issues/184) ([jfallows](https://github.com/jfallows))
- Support Kafka gRPC mapping [\#185](https://github.com/aklivity/zilla/issues/185) ([jfallows](https://github.com/jfallows))
- Support gRPC Kafka server streaming [\#186](https://github.com/aklivity/zilla/issues/186) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- CacheMergedIT.shouldFetchMergedMessageValues fails only on GitHub Actions [\#131](https://github.com/aklivity/zilla/issues/131) ([jfallows](https://github.com/jfallows))
- Flyweight wrapping error race condition [\#146](https://github.com/aklivity/zilla/issues/146) ([jfallows](https://github.com/jfallows))
- Add log + rollback on reconfigure errors [\#178](https://github.com/aklivity/zilla/pull/178) ([bmaidics](https://github.com/bmaidics))

**Closed issues:**

- Migrate `zilla` README from `zilla.json` to `zilla.yaml` [\#159](https://github.com/aklivity/zilla/issues/159) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Add schema for specifying an OpenID provider discovery endpoint [\#106](https://github.com/aklivity/zilla/pull/106) ([Alfusainey](https://github.com/Alfusainey))
- Dynamic config [\#141](https://github.com/aklivity/zilla/pull/141) ([bmaidics](https://github.com/bmaidics))
- Http dynamic configuration [\#156](https://github.com/aklivity/zilla/pull/156) ([bmaidics](https://github.com/bmaidics))
- Add a newline to the end of the config if it is not present [\#158](https://github.com/aklivity/zilla/pull/158) ([attilakreiner](https://github.com/attilakreiner))
- Flyweight wrapping error race condition fix [\#161](https://github.com/aklivity/zilla/pull/161) ([ankitk-me](https://github.com/ankitk-me))
- Update zilla readme to address yaml changes [\#162](https://github.com/aklivity/zilla/pull/162) ([ankitk-me](https://github.com/ankitk-me))
- Convert zilla spec config .json files to .yaml extension and syntax [\#165](https://github.com/aklivity/zilla/pull/165) ([ankitk-me](https://github.com/ankitk-me))
- Provide http\(s\) configuration server for zilla.yaml [\#166](https://github.com/aklivity/zilla/pull/166) ([bmaidics](https://github.com/bmaidics))
- Ignore shouldReconfigureWhenModifiedUsingComplexSymlinkChain [\#169](https://github.com/aklivity/zilla/pull/169) ([bmaidics](https://github.com/bmaidics))
- Support verbose schema output on startup [\#175](https://github.com/aklivity/zilla/pull/175) ([jfallows](https://github.com/jfallows))
- Enhance kafka binding to notify transition from historical to live messages [\#181](https://github.com/aklivity/zilla/pull/181) ([ankitk-me](https://github.com/ankitk-me))
- Fix incorrect Assertion in KafkaFunctionsTest [\#192](https://github.com/aklivity/zilla/pull/192) ([bmaidics](https://github.com/bmaidics))
- Change DumpCommandTest [\#194](https://github.com/aklivity/zilla/pull/194) ([bmaidics](https://github.com/bmaidics))
- Include license header check [\#206](https://github.com/aklivity/zilla/pull/206) ([jfallows](https://github.com/jfallows))
- Support eager evaluation of all Kafka filters [\#212](https://github.com/aklivity/zilla/pull/212) ([ankitk-me](https://github.com/ankitk-me))
- CacheMergedIT.shouldFetchMergedMessageValues failure on GitHub Actions fix [\#221](https://github.com/aklivity/zilla/pull/221) ([ankitk-me](https://github.com/ankitk-me))
- `grpc-kafka` feature baseline [\#225](https://github.com/aklivity/zilla/pull/225) ([jfallows](https://github.com/jfallows))
- Enhance config [\#228](https://github.com/aklivity/zilla/pull/228) ([akrambek](https://github.com/akrambek))
- Consumer group kafka function support [\#232](https://github.com/aklivity/zilla/pull/232) ([akrambek](https://github.com/akrambek))
- Fix typo in flow control, use `responseMax` instead of `requestMax` [\#237](https://github.com/aklivity/zilla/pull/237) ([akrambek](https://github.com/akrambek))
- Fix NPE caused by overrides [\#238](https://github.com/aklivity/zilla/pull/238) ([akrambek](https://github.com/akrambek))
- `grpc` binding spec and implementation [\#174](https://github.com/aklivity/zilla/pull/174) ([akrambek](https://github.com/akrambek))
- `grpc-kafka` mapping implementation [\#187](https://github.com/aklivity/zilla/pull/187) ([akrambek](https://github.com/akrambek))
- Fix typo and add missing dependency [\#197](https://github.com/aklivity/zilla/pull/197) ([akrambek](https://github.com/akrambek))
- `kafka-grpc` mapping [\#198](https://github.com/aklivity/zilla/pull/198) ([akrambek](https://github.com/akrambek))
- Support `options` in grpc-kafka [\#199](https://github.com/aklivity/zilla/pull/199) ([akrambek](https://github.com/akrambek))
- Grpc one way streaming [\#205](https://github.com/aklivity/zilla/pull/205) ([akrambek](https://github.com/akrambek))
- Fix imports and null filter if both key and headers are not specified [\#208](https://github.com/aklivity/zilla/pull/208) ([akrambek](https://github.com/akrambek))
- Fix number of signals in Kafka Grpc [\#210](https://github.com/aklivity/zilla/pull/210) ([akrambek](https://github.com/akrambek))
- Encode kafka progress as last message id [\#216](https://github.com/aklivity/zilla/pull/216) ([akrambek](https://github.com/akrambek))
- Move kafka-grpc options for grpc to with section of config [\#219](https://github.com/aklivity/zilla/pull/219) ([akrambek](https://github.com/akrambek))

## [0.9.42](https://github.com/aklivity/zilla/tree/0.9.42) (2023-01-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.41...0.9.42)

**Implemented enhancements:**

- Support YAML syntax for Zilla configuration [\#144](https://github.com/aklivity/zilla/issues/144) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Adding yaml support for zilla config [\#150](https://github.com/aklivity/zilla/pull/150) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.41](https://github.com/aklivity/zilla/tree/0.9.41) (2023-01-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.40...0.9.41)

**Merged pull requests:**

- Pass correct flag for delete payload [\#155](https://github.com/aklivity/zilla/pull/155) ([akrambek](https://github.com/akrambek))

## [0.9.40](https://github.com/aklivity/zilla/tree/0.9.40) (2023-01-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.37...0.9.40)

**Implemented enhancements:**

- Support `{{ mustache }}` syntax in zilla.json [\#91](https://github.com/aklivity/zilla/issues/91) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Adding support for Expression Resolver [\#143](https://github.com/aklivity/zilla/pull/143) ([ankitk-me](https://github.com/ankitk-me))

## [0.9.37](https://github.com/aklivity/zilla/tree/0.9.37) (2023-01-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.35...0.9.37)

**Implemented enhancements:**

- Follow standard layout for zilla files in docker image [\#140](https://github.com/aklivity/zilla/issues/140) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- NPE when reloading browser page, mid produce [\#151](https://github.com/aklivity/zilla/issues/151) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Modify the layout of zilla files on the docker image [\#142](https://github.com/aklivity/zilla/pull/142) ([attilakreiner](https://github.com/attilakreiner))
- Prevent NPE when kafka produce is canceled … [\#152](https://github.com/aklivity/zilla/pull/152) ([jfallows](https://github.com/jfallows))

## [0.9.35](https://github.com/aklivity/zilla/tree/0.9.35) (2023-01-18)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.34...0.9.35)

**Fixed bugs:**

- kafka cache treats non-compacted topics as compacted [\#147](https://github.com/aklivity/zilla/issues/147) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Skip ancestor messages for compacted topic configuration only [\#148](https://github.com/aklivity/zilla/pull/148) ([jfallows](https://github.com/jfallows))
- Resolve stall for large files served over HTTP/2 [\#149](https://github.com/aklivity/zilla/pull/149) ([jfallows](https://github.com/jfallows))

## [0.9.34](https://github.com/aklivity/zilla/tree/0.9.34) (2023-01-15)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.33...0.9.34)

**Implemented enhancements:**

- Support guarded identities in http-kafka and sse-kafka [\#145](https://github.com/aklivity/zilla/pull/145) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Add link to http proxy example [\#137](https://github.com/aklivity/zilla/pull/137) ([akrambek](https://github.com/akrambek))

## [0.9.33](https://github.com/aklivity/zilla/tree/0.9.33) (2022-12-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.32...0.9.33)

**Merged pull requests:**

- Http2 client support [\#127](https://github.com/aklivity/zilla/pull/127) ([akrambek](https://github.com/akrambek))
- Added Info & link for SASL/SCRAM Examples [\#132](https://github.com/aklivity/zilla/pull/132) ([ankitk-me](https://github.com/ankitk-me))
- Upgrade byteman and mockito to support JDK 19 class file format [\#133](https://github.com/aklivity/zilla/pull/133) ([jfallows](https://github.com/jfallows))

## [0.9.32](https://github.com/aklivity/zilla/tree/0.9.32) (2022-11-28)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.31...0.9.32)

**Implemented enhancements:**

- Implement `zilla dump` command similar to `tcpdump` [\#114](https://github.com/aklivity/zilla/issues/114) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Implement zilla dump command similar to tcpdump [\#121](https://github.com/aklivity/zilla/pull/121) ([bmaidics](https://github.com/bmaidics))
- Support SASL SCRAM authentication [\#126](https://github.com/aklivity/zilla/pull/126) ([ankitk-me](https://github.com/ankitk-me))
- Reduce pcap frame encoding overhead [\#129](https://github.com/aklivity/zilla/pull/129) ([jfallows](https://github.com/jfallows))
- Use try-with-resources to manage lifecycle of writer [\#130](https://github.com/aklivity/zilla/pull/130) ([jfallows](https://github.com/jfallows))

## [0.9.31](https://github.com/aklivity/zilla/tree/0.9.31) (2022-11-16)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.30...0.9.31)

**Implemented enhancements:**

- Remove merged from kafka binding configuration [\#108](https://github.com/aklivity/zilla/issues/108) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Zilla build fails on timeout [\#102](https://github.com/aklivity/zilla/issues/102) ([Alfusainey](https://github.com/Alfusainey))
- Error running http.kafka.oneway from zilla-examples [\#117](https://github.com/aklivity/zilla/issues/117) ([attilakreiner](https://github.com/attilakreiner))

**Merged pull requests:**

- BugFix: process configURL if the protocol is http [\#101](https://github.com/aklivity/zilla/pull/101) ([Alfusainey](https://github.com/Alfusainey))
- Document how to run the benchmark with Java 16+ [\#103](https://github.com/aklivity/zilla/pull/103) ([antonmry](https://github.com/antonmry))
- Increase frame count for byteman to find matching call stack method [\#104](https://github.com/aklivity/zilla/pull/104) ([jfallows](https://github.com/jfallows))
- Replace HttpRequest with buffer slot [\#105](https://github.com/aklivity/zilla/pull/105) ([akrambek](https://github.com/akrambek))
- Upgrade ANTLR version [\#118](https://github.com/aklivity/zilla/pull/118) ([jfallows](https://github.com/jfallows))
- Mark flyweight plugin goals @threadSafe [\#119](https://github.com/aklivity/zilla/pull/119) ([jfallows](https://github.com/jfallows))
- Fix NPE caused by no KafkaMergedDataEx present on the DATA frame... [\#120](https://github.com/aklivity/zilla/pull/120) ([attilakreiner](https://github.com/attilakreiner))
- Remove merged from kafka binding configuration [\#122](https://github.com/aklivity/zilla/pull/122) ([ankitk-me](https://github.com/ankitk-me))
- Adjust expectations to handle the case where we extend window max … [\#125](https://github.com/aklivity/zilla/pull/125) ([jfallows](https://github.com/jfallows))
- Fix uint32 as array length [\#128](https://github.com/aklivity/zilla/pull/128) ([akrambek](https://github.com/akrambek))

## [0.9.30](https://github.com/aklivity/zilla/tree/0.9.30) (2022-09-19)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.29...0.9.30)

**Fixed bugs:**

- Handle produce error [\#97](https://github.com/aklivity/zilla/pull/97) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Support reset extension in test engine [\#96](https://github.com/aklivity/zilla/pull/96) ([akrambek](https://github.com/akrambek))

## [0.9.29](https://github.com/aklivity/zilla/tree/0.9.29) (2022-08-29)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.28...0.9.29)

**Implemented enhancements:**

- Configurable acknowledgement mode for kafka binding [\#84](https://github.com/aklivity/zilla/issues/84) ([jfallows](https://github.com/jfallows))
- Configurable isolation level for kafka binding [\#85](https://github.com/aklivity/zilla/issues/85) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Add tests for distinct partition leader [\#92](https://github.com/aklivity/zilla/pull/92) ([akrambek](https://github.com/akrambek))
- Support configuration of produce acks [\#93](https://github.com/aklivity/zilla/pull/93) ([jfallows](https://github.com/jfallows))
- Support read committed and read uncommitted kafka isolation levels [\#94](https://github.com/aklivity/zilla/pull/94) ([jfallows](https://github.com/jfallows))
- Enhance kafka transaction scenarios… [\#95](https://github.com/aklivity/zilla/pull/95) ([jfallows](https://github.com/jfallows))
- Support SSE proxy [\#98](https://github.com/aklivity/zilla/pull/98) ([jfallows](https://github.com/jfallows))

## [0.9.28](https://github.com/aklivity/zilla/tree/0.9.28) (2022-07-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.27...0.9.28)

**Fixed bugs:**

- Scope topic partition leader info by both resolved binding and topic … [\#90](https://github.com/aklivity/zilla/pull/90) ([jfallows](https://github.com/jfallows))

## [0.9.27](https://github.com/aklivity/zilla/tree/0.9.27) (2022-07-08)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.26...0.9.27)

**Fixed bugs:**

- Investigate GitHub Actions build inconsistencies [\#23](https://github.com/aklivity/zilla/issues/23) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Fix github action [\#78](https://github.com/aklivity/zilla/pull/78) ([akrambek](https://github.com/akrambek))
- Increase jacoco coverage ratio [\#81](https://github.com/aklivity/zilla/pull/81) ([akrambek](https://github.com/akrambek))
- Execute engine openjmh microbenchmarks via shaded test jar [\#82](https://github.com/aklivity/zilla/pull/82) ([jfallows](https://github.com/jfallows))
- Updated the README [\#87](https://github.com/aklivity/zilla/pull/87) ([llukyanov](https://github.com/llukyanov))
- Make authorization accessor one instance per thread [\#88](https://github.com/aklivity/zilla/pull/88) ([akrambek](https://github.com/akrambek))
- Support SASL PLAIN mechanism [\#89](https://github.com/aklivity/zilla/pull/89) ([jfallows](https://github.com/jfallows))

## [0.9.26](https://github.com/aklivity/zilla/tree/0.9.26) (2022-06-10)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.25...0.9.26)

**Merged pull requests:**

- Support produce with no reply-to directly to Kafka topic [\#79](https://github.com/aklivity/zilla/pull/79) ([jfallows](https://github.com/jfallows))

## [0.9.25](https://github.com/aklivity/zilla/tree/0.9.25) (2022-06-09)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.24...0.9.25)

**Fixed bugs:**

- Ignore query parameter in http-filesystem mapping… [\#77](https://github.com/aklivity/zilla/pull/77) ([jfallows](https://github.com/jfallows))

## [0.9.24](https://github.com/aklivity/zilla/tree/0.9.24) (2022-06-08)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.23...0.9.24)

**Fixed bugs:**

- Malformed if-match value triggers exception [\#38](https://github.com/aklivity/zilla/issues/38) ([akrambek](https://github.com/akrambek))
- Extract credentials from HTTP path query string even when non-terminal parameter [\#73](https://github.com/aklivity/zilla/issues/73) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Skip adding if-match header to kafka message if etag not present [\#67](https://github.com/aklivity/zilla/pull/67) ([jfallows](https://github.com/jfallows))
- Include diagram in README [\#69](https://github.com/aklivity/zilla/pull/69) ([jfallows](https://github.com/jfallows))
- Add simple example and roadmap to README [\#70](https://github.com/aklivity/zilla/pull/70) ([jfallows](https://github.com/jfallows))
- Update README [\#72](https://github.com/aklivity/zilla/pull/72) ([jfallows](https://github.com/jfallows))
- Use & as end of token separator for query parameter values [\#74](https://github.com/aklivity/zilla/pull/74) ([jfallows](https://github.com/jfallows))
- Support path with query when routing http path conditions [\#75](https://github.com/aklivity/zilla/pull/75) ([jfallows](https://github.com/jfallows))
- Support query parameter in sse handshake [\#76](https://github.com/aklivity/zilla/pull/76) ([jfallows](https://github.com/jfallows))

## [0.9.23](https://github.com/aklivity/zilla/tree/0.9.23) (2022-05-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.22...0.9.23)

**Fixed bugs:**

- Ws to tls proxy misinterprets begin extension  [\#63](https://github.com/aklivity/zilla/issues/63) ([akrambek](https://github.com/akrambek))
- Allow tls trustcacerts option to work without vault [\#65](https://github.com/aklivity/zilla/issues/65) ([akrambek](https://github.com/akrambek))

**Merged pull requests:**

- Ignore Github Actions test [\#62](https://github.com/aklivity/zilla/pull/62) ([jfallows](https://github.com/jfallows))
- Check extension type id is proxy metadata in tls client and tcp client [\#64](https://github.com/aklivity/zilla/pull/64) ([jfallows](https://github.com/jfallows))
- Support trustcacerts without requiring a vault [\#66](https://github.com/aklivity/zilla/pull/66) ([jfallows](https://github.com/jfallows))

## [0.9.22](https://github.com/aklivity/zilla/tree/0.9.22) (2022-05-27)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.21...0.9.22)

**Merged pull requests:**

- Prepare for JWT example [\#61](https://github.com/aklivity/zilla/pull/61) ([jfallows](https://github.com/jfallows))

## [0.9.21](https://github.com/aklivity/zilla/tree/0.9.21) (2022-05-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.20...0.9.21)

**Implemented enhancements:**

- Require exit be omitted from tcp client configuration [\#40](https://github.com/aklivity/zilla/issues/40) ([jfallows](https://github.com/jfallows))
- Refer to sse-kafka event id progress as etag instead [\#43](https://github.com/aklivity/zilla/issues/43) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Ensure single fan-in point for fan server... [\#57](https://github.com/aklivity/zilla/pull/57) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Ignore Github Actions test [\#58](https://github.com/aklivity/zilla/pull/58) ([akrambek](https://github.com/akrambek))
- Rename progress to etag in sse-kafka binding event id format [\#59](https://github.com/aklivity/zilla/pull/59) ([jfallows](https://github.com/jfallows))
- Remove exit from tcp client binding schema [\#60](https://github.com/aklivity/zilla/pull/60) ([jfallows](https://github.com/jfallows))

## [0.9.20](https://github.com/aklivity/zilla/tree/0.9.20) (2022-05-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.19...0.9.20)

**Fixed bugs:**

- Clarify semantics of stream client index… [\#56](https://github.com/aklivity/zilla/pull/56) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Add the readme logo [\#54](https://github.com/aklivity/zilla/pull/54) ([akrambek](https://github.com/akrambek))
- Ignore GitHub Actions tests [\#55](https://github.com/aklivity/zilla/pull/55) ([akrambek](https://github.com/akrambek))

## [0.9.19](https://github.com/aklivity/zilla/tree/0.9.19) (2022-05-23)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.18...0.9.19)

**Merged pull requests:**

- Describe Zilla in README.md [\#52](https://github.com/aklivity/zilla/pull/52) ([jfallows](https://github.com/jfallows))
- Ensure single writer for kafka cache\_server and echo server [\#53](https://github.com/aklivity/zilla/pull/53) ([jfallows](https://github.com/jfallows))

## [0.9.18](https://github.com/aklivity/zilla/tree/0.9.18) (2022-05-22)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.17...0.9.18)

**Implemented enhancements:**

- Allow list of merged topics in kafka binding options to be optional [\#41](https://github.com/aklivity/zilla/issues/41) ([jfallows](https://github.com/jfallows))
- Optimize transfer-encoding for http-kafka correlated response [\#45](https://github.com/aklivity/zilla/issues/45) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Ensure kafka cache entry cannot grow... [\#49](https://github.com/aklivity/zilla/pull/49) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Ensure kafka producer stream has initialized with available window... [\#46](https://github.com/aklivity/zilla/pull/46) ([jfallows](https://github.com/jfallows))
- Use application/octet-stream as default content-type [\#47](https://github.com/aklivity/zilla/pull/47) ([jfallows](https://github.com/jfallows))
- Use content-length instead of transfer-encoding chunked for correlated responses [\#50](https://github.com/aklivity/zilla/pull/50) ([jfallows](https://github.com/jfallows))
- Support merged topics across partitions by default … [\#51](https://github.com/aklivity/zilla/pull/51) ([jfallows](https://github.com/jfallows))

## [0.9.17](https://github.com/aklivity/zilla/tree/0.9.17) (2022-05-13)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.16...0.9.17)

**Merged pull requests:**

- Support message trailers in kafka cache produce client [\#37](https://github.com/aklivity/zilla/pull/37) ([jfallows](https://github.com/jfallows))

## [0.9.16](https://github.com/aklivity/zilla/tree/0.9.16) (2022-05-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.15...0.9.16)

**Implemented enhancements:**

- Support tombstone messages via sse-kafka binding [\#25](https://github.com/aklivity/zilla/issues/25) ([jfallows](https://github.com/jfallows))
- Support etag in event id field for sse-kafka binding [\#26](https://github.com/aklivity/zilla/issues/26) ([jfallows](https://github.com/jfallows))
- Support key in event id field for sse-kafka binding [\#27](https://github.com/aklivity/zilla/issues/27) ([jfallows](https://github.com/jfallows))
- Enhance http-kafka idempotency key [\#28](https://github.com/aklivity/zilla/issues/28) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Handle null kafka message payload [\#29](https://github.com/aklivity/zilla/pull/29) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Include content length 0 in explicit status 404 response [\#24](https://github.com/aklivity/zilla/pull/24) ([jfallows](https://github.com/jfallows))
- Send SSE delete event for sse-kafka binding … [\#30](https://github.com/aklivity/zilla/pull/30) ([jfallows](https://github.com/jfallows))
- Support key and etag in event id [\#31](https://github.com/aklivity/zilla/pull/31) ([jfallows](https://github.com/jfallows))
- Support SuppressWarnings annotation [\#32](https://github.com/aklivity/zilla/pull/32) ([akrambek](https://github.com/akrambek))
- Support M1 chip docker image [\#33](https://github.com/aklivity/zilla/pull/33) ([akrambek](https://github.com/akrambek))
- Support md5 hash of headers and payload to augment zilla:correlation-id [\#34](https://github.com/aklivity/zilla/pull/34) ([jfallows](https://github.com/jfallows))
- Include content-length 0 on implicit 404 and 400 responses [\#35](https://github.com/aklivity/zilla/pull/35) ([jfallows](https://github.com/jfallows))
- Support idempotencyKey for http-kafka produce key [\#36](https://github.com/aklivity/zilla/pull/36) ([jfallows](https://github.com/jfallows))

## [0.9.15](https://github.com/aklivity/zilla/tree/0.9.15) (2022-05-12)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.14...0.9.15)

**Implemented enhancements:**

- http-kafka binding [\#17](https://github.com/aklivity/zilla/pull/17) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Support omitting options from http-kafka binding config [\#20](https://github.com/aklivity/zilla/pull/20) ([jfallows](https://github.com/jfallows))
- Support initialSeq and initialAck being equal but non-zero [\#21](https://github.com/aklivity/zilla/pull/21) ([jfallows](https://github.com/jfallows))
- Support default idempotency key and sync request response … [\#22](https://github.com/aklivity/zilla/pull/22) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- http binding implicit transfer-encoding chunked … [\#18](https://github.com/aklivity/zilla/pull/18) ([jfallows](https://github.com/jfallows))
- Improve http-kafka get items scenarios … [\#19](https://github.com/aklivity/zilla/pull/19) ([jfallows](https://github.com/jfallows))

## [0.9.14](https://github.com/aklivity/zilla/tree/0.9.14) (2022-03-26)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.13...0.9.14)

**Implemented enhancements:**

- Promote guard-jwt from incubator [\#16](https://github.com/aklivity/zilla/pull/16) ([jfallows](https://github.com/jfallows))

## [0.9.13](https://github.com/aklivity/zilla/tree/0.9.13) (2022-03-25)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.12...0.9.13)

**Implemented enhancements:**

- Promote binding-filesystem and binding-http-filesystem from incubator [\#15](https://github.com/aklivity/zilla/pull/15) ([jfallows](https://github.com/jfallows))

## [0.9.12](https://github.com/aklivity/zilla/tree/0.9.12) (2022-03-25)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.9.9...0.9.12)

**Implemented enhancements:**

- Promote binding-sse-kafka from incubator [\#14](https://github.com/aklivity/zilla/pull/14) ([jfallows](https://github.com/jfallows))

## [0.9.9](https://github.com/aklivity/zilla/tree/0.9.9) (2022-03-24)

[Full Changelog](https://github.com/aklivity/zilla/compare/0.5.0...0.9.9)

**Implemented enhancements:**

- Guard API [\#8](https://github.com/aklivity/zilla/pull/8) ([jfallows](https://github.com/jfallows))
- filesystem binding and http-filesystem binding [\#10](https://github.com/aklivity/zilla/pull/10) ([jfallows](https://github.com/jfallows))
- Support docker image [\#13](https://github.com/aklivity/zilla/pull/13) ([jfallows](https://github.com/jfallows))

**Fixed bugs:**

- Improve coverage for sse binding deferred end and fix state transition bug [\#11](https://github.com/aklivity/zilla/pull/11) ([jfallows](https://github.com/jfallows))

**Merged pull requests:**

- Binding to map from SSE to Kafka [\#4](https://github.com/aklivity/zilla/pull/4) ([jfallows](https://github.com/jfallows))
- Support CORS http/1.1 and http/2 [\#5](https://github.com/aklivity/zilla/pull/5) ([jfallows](https://github.com/jfallows))
- Test verify JWT roles when index differs [\#9](https://github.com/aklivity/zilla/pull/9) ([jfallows](https://github.com/jfallows))

## [0.5.0](https://github.com/aklivity/zilla/tree/0.5.0) (2021-12-29)

**Fixed bugs:**

- Mockito test failure only on GitHub Actions [\#3](https://github.com/aklivity/zilla/issues/3) ([jfallows](https://github.com/jfallows))
