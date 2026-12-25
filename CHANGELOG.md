# Changelog

## [0.14.0](https://github.com/porturl/porturl-backend/compare/v0.13.0...v0.14.0) (2026-12-25)


### Features

* add build information ([5898a85](https://github.com/porturl/porturl-backend/commit/5898a859e4923aaa184ea16f7dfcf6ab7fd8f1bc))
* add configurable instance branding with default color scheme ([ee24837](https://github.com/porturl/porturl-backend/commit/ee24837f6d72ccd31b61e85fc03b2306f801fb56))
* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add flag to fully disable (default) otel logs/traces/metrics collection ([01bdc7c](https://github.com/porturl/porturl-backend/commit/01bdc7cb9eeb249f951b87ff07a32e3c39eb5ff1))
* add full docker compose for local development (untested) ([bcea8d8](https://github.com/porturl/porturl-backend/commit/bcea8d8676927e0c36f678ae1753a379d36fe93f))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add small script to add adb portforwarding ([3faca65](https://github.com/porturl/porturl-backend/commit/3faca65cb2d1632813ea7da281e58c1e24357c19))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* Add support for linking external Keycloak Clients and Cross-Realm roles ([0edbd3c](https://github.com/porturl/porturl-backend/commit/0edbd3c53366a9ee4f9d7d4f13f613066a559d75))
* add support for opentelemetry tracing (untested) ([6954b64](https://github.com/porturl/porturl-backend/commit/6954b6411e7c6982cb2ef8a9054a02d3492f708f))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* add WebAuthn Relying Party for Android Restore Credentials ([#277](https://github.com/porturl/porturl-backend/issues/277)) ([ad0316d](https://github.com/porturl/porturl-backend/commit/ad0316d344eab08c68e04c544980bbab0cf0ebf8))
* add yaml backend which can be used for infrastruture as code (kubernetes configmap/puppet/...), editing within the app save the changes back to yaml but the admin has to make sure those changes are persisted otherwise they will be overwritten by puppet/argocd/... ([d975a0b](https://github.com/porturl/porturl-backend/commit/d975a0bf23a0a59df84d5a575a9ebf31924d6fb0))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* allow listing realms and filter everything internal from keycloak/porturl ([9a5ea6f](https://github.com/porturl/porturl-backend/commit/9a5ea6fd43a647b879fbddc7da7b6cf35e39476d))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* filter roles (hide keycloak internal) ([1198d98](https://github.com/porturl/porturl-backend/commit/1198d982ca2c075a38dac80b5e8592f1aa640b2f))
* icon fetching from slfh.st or the favicon of the app itself ([85a69e6](https://github.com/porturl/porturl-backend/commit/85a69e65e4baba72019ebf2ecd50e355d26eab51))
* import/export of apps and categories ([db49bac](https://github.com/porturl/porturl-backend/commit/db49bacb790e9ce0e6b84b76feace83d69e6b4e3))
* listview and alphabetical sorting as setting ([661ed6a](https://github.com/porturl/porturl-backend/commit/661ed6a64874fc59e2a0e0e1699a21136731e8d0))
* manage roles in clients, add cross realm/client management, use dedicated client in master realm for cross realm management, update deps ([9979b05](https://github.com/porturl/porturl-backend/commit/9979b05957efc018907a5d3b613f63b9f9e5c372))
* send Keycloak password setup email for new users and allow resending ([#278](https://github.com/porturl/porturl-backend/issues/278)) ([dc97264](https://github.com/porturl/porturl-backend/commit/dc972642df662b7b377ed08f088370f5398bcc6c))
* support react admin paging ([004b376](https://github.com/porturl/porturl-backend/commit/004b3766f6ccf713488d5228f249ec23be67b6df))
* support user profile editing, names, local avatars, and cross-realm sync ([a15ff0f](https://github.com/porturl/porturl-backend/commit/a15ff0f0d74fc5caf20ca2421add1abc790d2fc1))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))
* use isolated chrome session with sso bridge ([745b70a](https://github.com/porturl/porturl-backend/commit/745b70ab49f64b03d3ab1651ee2b6de8437a5ba4))


### Bug Fixes

* 404 on user sync ([be73b1b](https://github.com/porturl/porturl-backend/commit/be73b1b122f3c5bfce60719ad0e2959c89c742d7))
* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* add missing permissions ([bac7576](https://github.com/porturl/porturl-backend/commit/bac7576646f782adc76e7b63e060a0ba06be1b12))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* broken images due to traefik proxy https rewrite ([2d4e8ad](https://github.com/porturl/porturl-backend/commit/2d4e8addefcd6b463bf22f4e53440b78eb68bf26))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* default sortorder alphabetical ([9440706](https://github.com/porturl/porturl-backend/commit/94407064744537ad2f47e3d66e8d88d0282a030b))
* **deps:** bump actions/download-artifact from 8.0.1 to 8.0.2 ([#238](https://github.com/porturl/porturl-backend/issues/238)) ([2443925](https://github.com/porturl/porturl-backend/commit/24439252f788d49dd57f25eda6ecdd92706ae2de))
* **deps:** bump actions/setup-java from 5.2.0 to 5.4.0 ([#197](https://github.com/porturl/porturl-backend/issues/197)) ([33b75c0](https://github.com/porturl/porturl-backend/commit/33b75c09dba9564d705490da7a50d567dfaa8518))
* **deps:** bump actions/setup-java from 5.4.0 to 6.3.0 ([#234](https://github.com/porturl/porturl-backend/issues/234)) ([03da82b](https://github.com/porturl/porturl-backend/commit/03da82be519f85eec7fff756d118ccc01765f68e))
* **deps:** bump actions/upload-artifact from 7.0.1 to 7.0.2 ([#235](https://github.com/porturl/porturl-backend/issues/235)) ([def0142](https://github.com/porturl/porturl-backend/commit/def0142721417115041b4a461935aee322867405))
* **deps:** bump docker/build-push-action from 7.1.0 to 7.2.0 ([#170](https://github.com/porturl/porturl-backend/issues/170)) ([866e297](https://github.com/porturl/porturl-backend/commit/866e29706ca0a5afc7c8e66f226b71685cc6b332))
* **deps:** bump docker/build-push-action from 7.2.0 to 7.3.0 ([#200](https://github.com/porturl/porturl-backend/issues/200)) ([c014090](https://github.com/porturl/porturl-backend/commit/c014090ebcd0d48b75bd0c4b94892495b0ab9cb2))
* **deps:** bump docker/build-push-action from 7.3.0 to 7.4.0 ([#231](https://github.com/porturl/porturl-backend/issues/231)) ([49dfcde](https://github.com/porturl/porturl-backend/commit/49dfcdedffa66d4088b797b68018365cd0ae4c76))
* **deps:** bump docker/login-action from 4.1.0 to 4.2.0 ([#174](https://github.com/porturl/porturl-backend/issues/174)) ([a892477](https://github.com/porturl/porturl-backend/commit/a892477548d28e3348a82f59e9ed2e5bd62b1805))
* **deps:** bump docker/login-action from 4.2.0 to 4.6.0 ([#213](https://github.com/porturl/porturl-backend/issues/213)) ([e9b8c2b](https://github.com/porturl/porturl-backend/commit/e9b8c2bd680e67f7256f649f90aadf4eda042613))
* **deps:** bump docker/login-action from 4.6.0 to 4.8.0 ([#232](https://github.com/porturl/porturl-backend/issues/232)) ([287ba58](https://github.com/porturl/porturl-backend/commit/287ba58c99fec8b19646935d23e29ed951ab9424))
* **deps:** bump docker/setup-buildx-action from 4.0.0 to 4.1.0 ([#171](https://github.com/porturl/porturl-backend/issues/171)) ([4ed6141](https://github.com/porturl/porturl-backend/commit/4ed6141309a60e65eb14f465872bcf3b5b2c0b89))
* **deps:** bump docker/setup-buildx-action from 4.1.0 to 4.4.1 ([#239](https://github.com/porturl/porturl-backend/issues/239)) ([d7b3b11](https://github.com/porturl/porturl-backend/commit/d7b3b115c5331cfb4378a3659b2f841e1fce24d4))
* **deps:** bump docker/setup-qemu-action from 4.0.0 to 4.1.0 ([#173](https://github.com/porturl/porturl-backend/issues/173)) ([2b61df0](https://github.com/porturl/porturl-backend/commit/2b61df0cb3e4734ed1bd41469ac0708c69a18dc3))
* **deps:** bump docker/setup-qemu-action from 4.1.0 to 4.2.0 ([#211](https://github.com/porturl/porturl-backend/issues/211)) ([be76d89](https://github.com/porturl/porturl-backend/commit/be76d896b74f35718ac42b6549928984b211bc4a))
* **deps:** bump docker/setup-qemu-action from 4.2.0 to 4.4.0 ([#236](https://github.com/porturl/porturl-backend/issues/236)) ([64feebb](https://github.com/porturl/porturl-backend/commit/64feebb2156c12847b1213e2fdbeb7abc46e124e))
* **deps:** bump graalvm/setup-graalvm from 1.5.2 to 1.5.3 ([#158](https://github.com/porturl/porturl-backend/issues/158)) ([69db4fe](https://github.com/porturl/porturl-backend/commit/69db4fe87056c7304340c069f9a7f71456756a11))
* **deps:** bump graalvm/setup-graalvm from 1.5.3 to 1.5.4 ([#179](https://github.com/porturl/porturl-backend/issues/179)) ([8158bef](https://github.com/porturl/porturl-backend/commit/8158bef429411aebea19ddb91a8407a4101e3e90))
* **deps:** bump graalvm/setup-graalvm from 1.5.4 to 1.5.6 ([#188](https://github.com/porturl/porturl-backend/issues/188)) ([5bb6e8c](https://github.com/porturl/porturl-backend/commit/5bb6e8c175be6e241dadb726a6ce50f90505f62d))
* **deps:** bump graalvm/setup-graalvm from 1.5.6 to 1.6.0 ([#198](https://github.com/porturl/porturl-backend/issues/198)) ([7ceb669](https://github.com/porturl/porturl-backend/commit/7ceb6698ca74a438b0dcbe6abb8fa15e84be3874))
* **deps:** bump graalvm/setup-graalvm from 1.6.0 to 1.6.3 ([#204](https://github.com/porturl/porturl-backend/issues/204)) ([c1f9e6a](https://github.com/porturl/porturl-backend/commit/c1f9e6a3f41b2219c603e1cc048a6dd9a2a2e26c))
* **deps:** bump graalvm/setup-graalvm from 1.6.3 to 1.6.11 ([#233](https://github.com/porturl/porturl-backend/issues/233)) ([eb077eb](https://github.com/porturl/porturl-backend/commit/eb077eb9ea7a5f519a1100f49c8177a999ac68f9))
* **deps:** bump gradle-wrapper from 9.5.0 to 9.5.1 ([#168](https://github.com/porturl/porturl-backend/issues/168)) ([e607ce2](https://github.com/porturl/porturl-backend/commit/e607ce2b58d26e40f01b316a59c407dd7b7c9155))
* **deps:** bump gradle-wrapper from 9.5.1 to 9.6.1 ([#194](https://github.com/porturl/porturl-backend/issues/194)) ([92b63f6](https://github.com/porturl/porturl-backend/commit/92b63f63d2b2dc1b650e37aab0b83dc045a12d42))
* **deps:** bump gradle/actions/setup-gradle ([#237](https://github.com/porturl/porturl-backend/issues/237)) ([b4e7379](https://github.com/porturl/porturl-backend/commit/b4e73791a495c64c74eda7225c6c883f91975e90))
* **deps:** bump io.opentelemetry.instrumentation:opentelemetry-logback-appender-1.0 ([#191](https://github.com/porturl/porturl-backend/issues/191)) ([5954138](https://github.com/porturl/porturl-backend/commit/59541388bab16a459712c2bf4a455b04240771b7))
* **deps:** bump io.swagger.core.v3:swagger-annotations ([#169](https://github.com/porturl/porturl-backend/issues/169)) ([869810f](https://github.com/porturl/porturl-backend/commit/869810f87454a3e0d72064b479c38f41831b1a9a))
* **deps:** bump io.swagger.core.v3:swagger-annotations ([#183](https://github.com/porturl/porturl-backend/issues/183)) ([07471bc](https://github.com/porturl/porturl-backend/commit/07471bc6714400ddb394e6f3f6ffb0462b1e2b7f))
* **deps:** bump logback from 1.5.32 to 1.5.34 ([#180](https://github.com/porturl/porturl-backend/issues/180)) ([fb2ea03](https://github.com/porturl/porturl-backend/commit/fb2ea03bce8e495ce90039921ef1a342eac5174e))
* **deps:** bump logback from 1.5.34 to 1.5.38 ([#203](https://github.com/porturl/porturl-backend/issues/203)) ([402c2cd](https://github.com/porturl/porturl-backend/commit/402c2cd3fb2d5358a4390d614996e71eb2d0e65b))
* **deps:** bump madrapps/jacoco-report from 1.7.2 to 1.8.0 ([#181](https://github.com/porturl/porturl-backend/issues/181)) ([ee78331](https://github.com/porturl/porturl-backend/commit/ee78331e473e013d2d74c55d9581058fba211611))
* **deps:** bump org.graalvm.buildtools.native from 1.1.0 to 1.1.2 ([#187](https://github.com/porturl/porturl-backend/issues/187)) ([593fb90](https://github.com/porturl/porturl-backend/commit/593fb9054e2571a48b40bfe92b76abba7f8791d6))
* **deps:** bump org.openapi.generator from 7.22.0 to 7.23.0 ([#192](https://github.com/porturl/porturl-backend/issues/192)) ([766c194](https://github.com/porturl/porturl-backend/commit/766c194b0962ee98f9c9d58206a571b7cef19f1b))
* **deps:** bump org.sonarqube from 7.3.0.8198 to 7.3.1.8318 ([#182](https://github.com/porturl/porturl-backend/issues/182)) ([09465ef](https://github.com/porturl/porturl-backend/commit/09465efe867bc18cb69f5a89bf02869261e535e5))
* **deps:** bump org.springframework.boot from 4.0.6 to 4.1.0 ([#189](https://github.com/porturl/porturl-backend/issues/189)) ([b5ebbf4](https://github.com/porturl/porturl-backend/commit/b5ebbf44d6757c509df31a91250df1ef7e642de1))
* **deps:** bump org.springframework.cloud:spring-cloud-dependencies ([#193](https://github.com/porturl/porturl-backend/issues/193)) ([33dcd61](https://github.com/porturl/porturl-backend/commit/33dcd61cba6f1bf1087cd6a62417cb14725f54dd))
* **deps:** pin dependencies ([#241](https://github.com/porturl/porturl-backend/issues/241)) ([448100e](https://github.com/porturl/porturl-backend/commit/448100edcd2f08c0642f8d00614ef42a46692e44))
* **deps:** pin dependencies ([#256](https://github.com/porturl/porturl-backend/issues/256)) ([be39c5f](https://github.com/porturl/porturl-backend/commit/be39c5fa819eedf1d2775035b16c2cbdb3f3e2ce))
* **deps:** update actions/checkout action to v7 ([#245](https://github.com/porturl/porturl-backend/issues/245)) ([5d4dd96](https://github.com/porturl/porturl-backend/commit/5d4dd960e434e391b7fbc0184caccedb101478a1))
* **deps:** update actions/checkout digest to d23441a ([#242](https://github.com/porturl/porturl-backend/issues/242)) ([744a31f](https://github.com/porturl/porturl-backend/commit/744a31fb6cfba98e9ae2581105acec1568ade5e8))
* **deps:** update actions/setup-java action to v6 ([#246](https://github.com/porturl/porturl-backend/issues/246)) ([9bdb157](https://github.com/porturl/porturl-backend/commit/9bdb157413c058df33f41007e18ffe1737c6b9eb))
* **deps:** update actions/setup-java digest to b6effb0 ([#243](https://github.com/porturl/porturl-backend/issues/243)) ([2d48558](https://github.com/porturl/porturl-backend/commit/2d485586e8cab1dd918f913c4e3583173a8a36fe))
* **deps:** update dependency org.graalvm.buildtools.native to v1.1.21 ([#267](https://github.com/porturl/porturl-backend/issues/267)) ([68e9a84](https://github.com/porturl/porturl-backend/commit/68e9a8465465c2a28dc85daa465c32f10660a08d))
* **deps:** update dependency org.springframework.boot to v4.2.1 ([#284](https://github.com/porturl/porturl-backend/issues/284)) ([a729baa](https://github.com/porturl/porturl-backend/commit/a729baae92d2557921f89b914fa85bdd6a2b7d13))
* **deps:** update dependency org.springframework.cloud:spring-cloud-dependencies to v2026.0.1 ([#285](https://github.com/porturl/porturl-backend/issues/285)) ([8d9bac5](https://github.com/porturl/porturl-backend/commit/8d9bac5b9620f18048853b9efea23ab442076bc0))
* **deps:** update docker.io/postgres docker tag to v19 ([#247](https://github.com/porturl/porturl-backend/issues/247)) ([7a2b786](https://github.com/porturl/porturl-backend/commit/7a2b786290ac7d6e83c4fd3a5711d4921b56e88a))
* **deps:** update gcr.io/distroless/base-debian13:nonroot docker digest to 90ec1ff ([#262](https://github.com/porturl/porturl-backend/issues/262)) ([524162d](https://github.com/porturl/porturl-backend/commit/524162dd3e968c0c95b9c8f1e9ed9d2d1087e0fc))
* **deps:** update gcr.io/distroless/java25-debian13:nonroot docker digest to 1824306 ([#263](https://github.com/porturl/porturl-backend/issues/263)) ([ea8c5ec](https://github.com/porturl/porturl-backend/commit/ea8c5ec0d8a97e4516984065f75d694e0a0362d9))
* **deps:** update github-actions ([#280](https://github.com/porturl/porturl-backend/issues/280)) ([4bfc9f7](https://github.com/porturl/porturl-backend/commit/4bfc9f7899b7e00a417d5d252ef5253cdd29ffda))
* **deps:** update googleapis/release-please-action digest to 27f1e90 ([#283](https://github.com/porturl/porturl-backend/issues/283)) ([b17afcf](https://github.com/porturl/porturl-backend/commit/b17afcf3d1d4c1a417ec194408886f871e9f68f5))
* **deps:** update googleapis/release-please-action digest to 668c1de ([#272](https://github.com/porturl/porturl-backend/issues/272)) ([2d47d2d](https://github.com/porturl/porturl-backend/commit/2d47d2df5d701d79ffcf6afb60a742f1b48e596e))
* **deps:** update gradle to v9.9.4 ([#273](https://github.com/porturl/porturl-backend/issues/273)) ([1f4a8cb](https://github.com/porturl/porturl-backend/commit/1f4a8cb07b3bbbeec81c158a38cf9d394c1bda17))
* **deps:** update gradle/actions digest to 8da46b5 ([#244](https://github.com/porturl/porturl-backend/issues/244)) ([c1b2ab6](https://github.com/porturl/porturl-backend/commit/c1b2ab6a005966de8d4d0efd42ebff49007bd717))
* **deps:** update logback monorepo to v1.6.10 ([#286](https://github.com/porturl/porturl-backend/issues/286)) ([163f9e2](https://github.com/porturl/porturl-backend/commit/163f9e2d7686340e5aa60b242d9e43a6e7696aa3))
* **deps:** update springdocopenapi to v3.3.0 ([#281](https://github.com/porturl/porturl-backend/issues/281)) ([32484c0](https://github.com/porturl/porturl-backend/commit/32484c05b21560233a98e6f872d62a79e2644032))
* disabling telemetry actually works now ([a1d75a3](https://github.com/porturl/porturl-backend/commit/a1d75a3b08dae4e8dd3b09d84a466833d40a3a28))
* do the tagging immediately to prevent wrong release-please pr changelogs ([e6db721](https://github.com/porturl/porturl-backend/commit/e6db721c6c915e0604a3532c185290e7e220521b))
* do the tagging immediately to prevent wrong release-please pr changelogs ([d46b079](https://github.com/porturl/porturl-backend/commit/d46b0797bf752f797119f85c3f07e4f8bbeb3113))
* docker step fails due to missing tag ([2bc02a4](https://github.com/porturl/porturl-backend/commit/2bc02a4729703f8e2249920a844f2b85a4aa613b))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* first login not showing apps/categories due to race condition in user creation logic ([982d351](https://github.com/porturl/porturl-backend/commit/982d351da01da4f5a30c92dc0c43fc6c75afc9a4))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* improve custom sortorder/dragging ([c95625e](https://github.com/porturl/porturl-backend/commit/c95625e0ca8d06a15b1e0fe8b66641ea6620ec76))
* improve otel timeout strategy to only poll every 30seconds if endpoint is up ([1a850e2](https://github.com/porturl/porturl-backend/commit/1a850e20ad1f145e97cd894fa0c7858f01e1780c))
* label must exist first ([81edffd](https://github.com/porturl/porturl-backend/commit/81edffd4097d627e3f99df5d5c3f9993df38dd98))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* opentelemetry collection of logs, metrics and traces now actually works ([752d397](https://github.com/porturl/porturl-backend/commit/752d3972eb02137fea5d5bbf25edd723fa240ad1))
* provision cross-realm users and ensure access roles on role assignment ([58aa49b](https://github.com/porturl/porturl-backend/commit/58aa49bee00f3a4181bc95fae70cc654e7861b25))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* readd missing github release information ([03def02](https://github.com/porturl/porturl-backend/commit/03def0248644cef1fc51c7c84f7eb2224488e665))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* remove unused category enable/icon fields ([682ce61](https://github.com/porturl/porturl-backend/commit/682ce612460cc78d729bba58f9419ea84062d6da))
* repair broken profile image upload ([3c8a3aa](https://github.com/porturl/porturl-backend/commit/3c8a3aacc3e9b7346951153510eba29485395eae))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* set allowed and exposed headers ([0f4f53a](https://github.com/porturl/porturl-backend/commit/0f4f53a56ad01ab0d7d8a3415393b17599f9cb01))
* simplify icons (only one size) and fix setting on app creation ([f934ac5](https://github.com/porturl/porturl-backend/commit/f934ac58ab97f02b9df5b5b48e60b0034df59e87))
* startup works now without telemetry configured ([bca8172](https://github.com/porturl/porturl-backend/commit/bca81729e9832860ac41bd04160a6741f6ff3d5d))
* tests ([95fb1f2](https://github.com/porturl/porturl-backend/commit/95fb1f21256e009bbe997204c28db3e62aeb4b9b))
* unit tests ([46b4400](https://github.com/porturl/porturl-backend/commit/46b44003195e5bceda7ab596acd45c4fe7732982))
* update testdata script for removed category enable/icon fields, simplified icons for applications ([bc4d5f1](https://github.com/porturl/porturl-backend/commit/bc4d5f19e242e6d7d173c0e43a8c935acd07cb88))
* use debug loglevel instead of info for imagecleanup ([170216d](https://github.com/porturl/porturl-backend/commit/170216d0c156967d56b9ab2b8c4695258ad41b14))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use separate step for finishing release ([b8e721c](https://github.com/porturl/porturl-backend/commit/b8e721ca42f3d63cb64fc3424c8b5f879f6356f1))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* workaround for github.com/googleapis/release-please/issues/1650 ([7a47d65](https://github.com/porturl/porturl-backend/commit/7a47d65a066cf822b1601fed05e9887e39890fa7))
* workarounds for react admin frontend to work ([999b71d](https://github.com/porturl/porturl-backend/commit/999b71d3ff342120ac5503a48db0191dd32f5ca7))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))
* wrong indentation ([48e93b7](https://github.com/porturl/porturl-backend/commit/48e93b7435cac20dd9ebe8b0a6680ed0b1ad42f5))


### Documentation

* update keycloak setup docs and sample realms ([7b66ed5](https://github.com/porturl/porturl-backend/commit/7b66ed59c908bb6323d14832ef2fac870e4a4e68))

## [0.13.0](https://github.com/porturl/porturl-backend/compare/v0.12.0...v0.13.0) (2026-12-19)


### Features

* add configurable instance branding with default color scheme ([ee24837](https://github.com/porturl/porturl-backend/commit/ee24837f6d72ccd31b61e85fc03b2306f801fb56))
* add WebAuthn Relying Party for Android Restore Credentials ([#277](https://github.com/porturl/porturl-backend/issues/277)) ([ad0316d](https://github.com/porturl/porturl-backend/commit/ad0316d344eab08c68e04c544980bbab0cf0ebf8))
* send Keycloak password setup email for new users and allow resending ([#278](https://github.com/porturl/porturl-backend/issues/278)) ([dc97264](https://github.com/porturl/porturl-backend/commit/dc972642df662b7b377ed08f088370f5398bcc6c))
* support user profile editing, names, local avatars, and cross-realm sync ([a15ff0f](https://github.com/porturl/porturl-backend/commit/a15ff0f0d74fc5caf20ca2421add1abc790d2fc1))


### Bug Fixes

* **deps:** update dependency org.graalvm.buildtools.native to v1.1.21 ([#267](https://github.com/porturl/porturl-backend/issues/267)) ([68e9a84](https://github.com/porturl/porturl-backend/commit/68e9a8465465c2a28dc85daa465c32f10660a08d))
* **deps:** update dependency org.springframework.boot to v4.2.1 ([#284](https://github.com/porturl/porturl-backend/issues/284)) ([a729baa](https://github.com/porturl/porturl-backend/commit/a729baae92d2557921f89b914fa85bdd6a2b7d13))
* **deps:** update dependency org.springframework.cloud:spring-cloud-dependencies to v2026.0.1 ([#285](https://github.com/porturl/porturl-backend/issues/285)) ([8d9bac5](https://github.com/porturl/porturl-backend/commit/8d9bac5b9620f18048853b9efea23ab442076bc0))
* **deps:** update gcr.io/distroless/base-debian13:nonroot docker digest to 90ec1ff ([#262](https://github.com/porturl/porturl-backend/issues/262)) ([524162d](https://github.com/porturl/porturl-backend/commit/524162dd3e968c0c95b9c8f1e9ed9d2d1087e0fc))
* **deps:** update gcr.io/distroless/java25-debian13:nonroot docker digest to 1824306 ([#263](https://github.com/porturl/porturl-backend/issues/263)) ([ea8c5ec](https://github.com/porturl/porturl-backend/commit/ea8c5ec0d8a97e4516984065f75d694e0a0362d9))
* **deps:** update github-actions ([#280](https://github.com/porturl/porturl-backend/issues/280)) ([4bfc9f7](https://github.com/porturl/porturl-backend/commit/4bfc9f7899b7e00a417d5d252ef5253cdd29ffda))
* **deps:** update googleapis/release-please-action digest to 27f1e90 ([#283](https://github.com/porturl/porturl-backend/issues/283)) ([b17afcf](https://github.com/porturl/porturl-backend/commit/b17afcf3d1d4c1a417ec194408886f871e9f68f5))
* **deps:** update googleapis/release-please-action digest to 668c1de ([#272](https://github.com/porturl/porturl-backend/issues/272)) ([2d47d2d](https://github.com/porturl/porturl-backend/commit/2d47d2df5d701d79ffcf6afb60a742f1b48e596e))
* **deps:** update gradle to v9.9.4 ([#273](https://github.com/porturl/porturl-backend/issues/273)) ([1f4a8cb](https://github.com/porturl/porturl-backend/commit/1f4a8cb07b3bbbeec81c158a38cf9d394c1bda17))
* **deps:** update logback monorepo to v1.6.10 ([#286](https://github.com/porturl/porturl-backend/issues/286)) ([163f9e2](https://github.com/porturl/porturl-backend/commit/163f9e2d7686340e5aa60b242d9e43a6e7696aa3))
* **deps:** update springdocopenapi to v3.3.0 ([#281](https://github.com/porturl/porturl-backend/issues/281)) ([32484c0](https://github.com/porturl/porturl-backend/commit/32484c05b21560233a98e6f872d62a79e2644032))
* provision cross-realm users and ensure access roles on role assignment ([58aa49b](https://github.com/porturl/porturl-backend/commit/58aa49bee00f3a4181bc95fae70cc654e7861b25))

## [0.12.0](https://github.com/porturl/porturl-backend/compare/v0.11.0...v0.12.0) (2026-12-08)


### Features

* add build information ([5898a85](https://github.com/porturl/porturl-backend/commit/5898a859e4923aaa184ea16f7dfcf6ab7fd8f1bc))
* filter roles (hide keycloak internal) ([1198d98](https://github.com/porturl/porturl-backend/commit/1198d982ca2c075a38dac80b5e8592f1aa640b2f))
* icon fetching from slfh.st or the favicon of the app itself ([85a69e6](https://github.com/porturl/porturl-backend/commit/85a69e65e4baba72019ebf2ecd50e355d26eab51))
* support react admin paging ([004b376](https://github.com/porturl/porturl-backend/commit/004b3766f6ccf713488d5228f249ec23be67b6df))


### Bug Fixes

* 404 on user sync ([be73b1b](https://github.com/porturl/porturl-backend/commit/be73b1b122f3c5bfce60719ad0e2959c89c742d7))
* **deps:** bump actions/download-artifact from 8.0.1 to 8.0.2 ([#238](https://github.com/porturl/porturl-backend/issues/238)) ([2443925](https://github.com/porturl/porturl-backend/commit/24439252f788d49dd57f25eda6ecdd92706ae2de))
* **deps:** bump actions/setup-java from 5.2.0 to 5.4.0 ([#197](https://github.com/porturl/porturl-backend/issues/197)) ([33b75c0](https://github.com/porturl/porturl-backend/commit/33b75c09dba9564d705490da7a50d567dfaa8518))
* **deps:** bump actions/setup-java from 5.4.0 to 6.3.0 ([#234](https://github.com/porturl/porturl-backend/issues/234)) ([03da82b](https://github.com/porturl/porturl-backend/commit/03da82be519f85eec7fff756d118ccc01765f68e))
* **deps:** bump actions/upload-artifact from 7.0.1 to 7.0.2 ([#235](https://github.com/porturl/porturl-backend/issues/235)) ([def0142](https://github.com/porturl/porturl-backend/commit/def0142721417115041b4a461935aee322867405))
* **deps:** bump docker/build-push-action from 7.1.0 to 7.2.0 ([#170](https://github.com/porturl/porturl-backend/issues/170)) ([866e297](https://github.com/porturl/porturl-backend/commit/866e29706ca0a5afc7c8e66f226b71685cc6b332))
* **deps:** bump docker/build-push-action from 7.2.0 to 7.3.0 ([#200](https://github.com/porturl/porturl-backend/issues/200)) ([c014090](https://github.com/porturl/porturl-backend/commit/c014090ebcd0d48b75bd0c4b94892495b0ab9cb2))
* **deps:** bump docker/build-push-action from 7.3.0 to 7.4.0 ([#231](https://github.com/porturl/porturl-backend/issues/231)) ([49dfcde](https://github.com/porturl/porturl-backend/commit/49dfcdedffa66d4088b797b68018365cd0ae4c76))
* **deps:** bump docker/login-action from 4.1.0 to 4.2.0 ([#174](https://github.com/porturl/porturl-backend/issues/174)) ([a892477](https://github.com/porturl/porturl-backend/commit/a892477548d28e3348a82f59e9ed2e5bd62b1805))
* **deps:** bump docker/login-action from 4.2.0 to 4.6.0 ([#213](https://github.com/porturl/porturl-backend/issues/213)) ([e9b8c2b](https://github.com/porturl/porturl-backend/commit/e9b8c2bd680e67f7256f649f90aadf4eda042613))
* **deps:** bump docker/login-action from 4.6.0 to 4.8.0 ([#232](https://github.com/porturl/porturl-backend/issues/232)) ([287ba58](https://github.com/porturl/porturl-backend/commit/287ba58c99fec8b19646935d23e29ed951ab9424))
* **deps:** bump docker/setup-buildx-action from 4.0.0 to 4.1.0 ([#171](https://github.com/porturl/porturl-backend/issues/171)) ([4ed6141](https://github.com/porturl/porturl-backend/commit/4ed6141309a60e65eb14f465872bcf3b5b2c0b89))
* **deps:** bump docker/setup-buildx-action from 4.1.0 to 4.4.1 ([#239](https://github.com/porturl/porturl-backend/issues/239)) ([d7b3b11](https://github.com/porturl/porturl-backend/commit/d7b3b115c5331cfb4378a3659b2f841e1fce24d4))
* **deps:** bump docker/setup-qemu-action from 4.0.0 to 4.1.0 ([#173](https://github.com/porturl/porturl-backend/issues/173)) ([2b61df0](https://github.com/porturl/porturl-backend/commit/2b61df0cb3e4734ed1bd41469ac0708c69a18dc3))
* **deps:** bump docker/setup-qemu-action from 4.1.0 to 4.2.0 ([#211](https://github.com/porturl/porturl-backend/issues/211)) ([be76d89](https://github.com/porturl/porturl-backend/commit/be76d896b74f35718ac42b6549928984b211bc4a))
* **deps:** bump docker/setup-qemu-action from 4.2.0 to 4.4.0 ([#236](https://github.com/porturl/porturl-backend/issues/236)) ([64feebb](https://github.com/porturl/porturl-backend/commit/64feebb2156c12847b1213e2fdbeb7abc46e124e))
* **deps:** bump graalvm/setup-graalvm from 1.5.2 to 1.5.3 ([#158](https://github.com/porturl/porturl-backend/issues/158)) ([69db4fe](https://github.com/porturl/porturl-backend/commit/69db4fe87056c7304340c069f9a7f71456756a11))
* **deps:** bump graalvm/setup-graalvm from 1.5.3 to 1.5.4 ([#179](https://github.com/porturl/porturl-backend/issues/179)) ([8158bef](https://github.com/porturl/porturl-backend/commit/8158bef429411aebea19ddb91a8407a4101e3e90))
* **deps:** bump graalvm/setup-graalvm from 1.5.4 to 1.5.6 ([#188](https://github.com/porturl/porturl-backend/issues/188)) ([5bb6e8c](https://github.com/porturl/porturl-backend/commit/5bb6e8c175be6e241dadb726a6ce50f90505f62d))
* **deps:** bump graalvm/setup-graalvm from 1.5.6 to 1.6.0 ([#198](https://github.com/porturl/porturl-backend/issues/198)) ([7ceb669](https://github.com/porturl/porturl-backend/commit/7ceb6698ca74a438b0dcbe6abb8fa15e84be3874))
* **deps:** bump graalvm/setup-graalvm from 1.6.0 to 1.6.3 ([#204](https://github.com/porturl/porturl-backend/issues/204)) ([c1f9e6a](https://github.com/porturl/porturl-backend/commit/c1f9e6a3f41b2219c603e1cc048a6dd9a2a2e26c))
* **deps:** bump graalvm/setup-graalvm from 1.6.3 to 1.6.11 ([#233](https://github.com/porturl/porturl-backend/issues/233)) ([eb077eb](https://github.com/porturl/porturl-backend/commit/eb077eb9ea7a5f519a1100f49c8177a999ac68f9))
* **deps:** bump gradle-wrapper from 9.5.0 to 9.5.1 ([#168](https://github.com/porturl/porturl-backend/issues/168)) ([e607ce2](https://github.com/porturl/porturl-backend/commit/e607ce2b58d26e40f01b316a59c407dd7b7c9155))
* **deps:** bump gradle-wrapper from 9.5.1 to 9.6.1 ([#194](https://github.com/porturl/porturl-backend/issues/194)) ([92b63f6](https://github.com/porturl/porturl-backend/commit/92b63f63d2b2dc1b650e37aab0b83dc045a12d42))
* **deps:** bump gradle/actions/setup-gradle ([#237](https://github.com/porturl/porturl-backend/issues/237)) ([b4e7379](https://github.com/porturl/porturl-backend/commit/b4e73791a495c64c74eda7225c6c883f91975e90))
* **deps:** bump io.opentelemetry.instrumentation:opentelemetry-logback-appender-1.0 ([#191](https://github.com/porturl/porturl-backend/issues/191)) ([5954138](https://github.com/porturl/porturl-backend/commit/59541388bab16a459712c2bf4a455b04240771b7))
* **deps:** bump io.swagger.core.v3:swagger-annotations ([#169](https://github.com/porturl/porturl-backend/issues/169)) ([869810f](https://github.com/porturl/porturl-backend/commit/869810f87454a3e0d72064b479c38f41831b1a9a))
* **deps:** bump io.swagger.core.v3:swagger-annotations ([#183](https://github.com/porturl/porturl-backend/issues/183)) ([07471bc](https://github.com/porturl/porturl-backend/commit/07471bc6714400ddb394e6f3f6ffb0462b1e2b7f))
* **deps:** bump logback from 1.5.32 to 1.5.34 ([#180](https://github.com/porturl/porturl-backend/issues/180)) ([fb2ea03](https://github.com/porturl/porturl-backend/commit/fb2ea03bce8e495ce90039921ef1a342eac5174e))
* **deps:** bump logback from 1.5.34 to 1.5.38 ([#203](https://github.com/porturl/porturl-backend/issues/203)) ([402c2cd](https://github.com/porturl/porturl-backend/commit/402c2cd3fb2d5358a4390d614996e71eb2d0e65b))
* **deps:** bump madrapps/jacoco-report from 1.7.2 to 1.8.0 ([#181](https://github.com/porturl/porturl-backend/issues/181)) ([ee78331](https://github.com/porturl/porturl-backend/commit/ee78331e473e013d2d74c55d9581058fba211611))
* **deps:** bump org.graalvm.buildtools.native from 1.1.0 to 1.1.2 ([#187](https://github.com/porturl/porturl-backend/issues/187)) ([593fb90](https://github.com/porturl/porturl-backend/commit/593fb9054e2571a48b40bfe92b76abba7f8791d6))
* **deps:** bump org.openapi.generator from 7.22.0 to 7.23.0 ([#192](https://github.com/porturl/porturl-backend/issues/192)) ([766c194](https://github.com/porturl/porturl-backend/commit/766c194b0962ee98f9c9d58206a571b7cef19f1b))
* **deps:** bump org.sonarqube from 7.3.0.8198 to 7.3.1.8318 ([#182](https://github.com/porturl/porturl-backend/issues/182)) ([09465ef](https://github.com/porturl/porturl-backend/commit/09465efe867bc18cb69f5a89bf02869261e535e5))
* **deps:** bump org.springframework.boot from 4.0.6 to 4.1.0 ([#189](https://github.com/porturl/porturl-backend/issues/189)) ([b5ebbf4](https://github.com/porturl/porturl-backend/commit/b5ebbf44d6757c509df31a91250df1ef7e642de1))
* **deps:** bump org.springframework.cloud:spring-cloud-dependencies ([#193](https://github.com/porturl/porturl-backend/issues/193)) ([33dcd61](https://github.com/porturl/porturl-backend/commit/33dcd61cba6f1bf1087cd6a62417cb14725f54dd))
* **deps:** pin dependencies ([#241](https://github.com/porturl/porturl-backend/issues/241)) ([448100e](https://github.com/porturl/porturl-backend/commit/448100edcd2f08c0642f8d00614ef42a46692e44))
* **deps:** pin dependencies ([#256](https://github.com/porturl/porturl-backend/issues/256)) ([be39c5f](https://github.com/porturl/porturl-backend/commit/be39c5fa819eedf1d2775035b16c2cbdb3f3e2ce))
* **deps:** update actions/checkout action to v7 ([#245](https://github.com/porturl/porturl-backend/issues/245)) ([5d4dd96](https://github.com/porturl/porturl-backend/commit/5d4dd960e434e391b7fbc0184caccedb101478a1))
* **deps:** update actions/checkout digest to d23441a ([#242](https://github.com/porturl/porturl-backend/issues/242)) ([744a31f](https://github.com/porturl/porturl-backend/commit/744a31fb6cfba98e9ae2581105acec1568ade5e8))
* **deps:** update actions/setup-java action to v6 ([#246](https://github.com/porturl/porturl-backend/issues/246)) ([9bdb157](https://github.com/porturl/porturl-backend/commit/9bdb157413c058df33f41007e18ffe1737c6b9eb))
* **deps:** update actions/setup-java digest to b6effb0 ([#243](https://github.com/porturl/porturl-backend/issues/243)) ([2d48558](https://github.com/porturl/porturl-backend/commit/2d485586e8cab1dd918f913c4e3583173a8a36fe))
* **deps:** update docker.io/postgres docker tag to v19 ([#247](https://github.com/porturl/porturl-backend/issues/247)) ([7a2b786](https://github.com/porturl/porturl-backend/commit/7a2b786290ac7d6e83c4fd3a5711d4921b56e88a))
* **deps:** update gradle/actions digest to 8da46b5 ([#244](https://github.com/porturl/porturl-backend/issues/244)) ([c1b2ab6](https://github.com/porturl/porturl-backend/commit/c1b2ab6a005966de8d4d0efd42ebff49007bd717))
* improve custom sortorder/dragging ([c95625e](https://github.com/porturl/porturl-backend/commit/c95625e0ca8d06a15b1e0fe8b66641ea6620ec76))
* set allowed and exposed headers ([0f4f53a](https://github.com/porturl/porturl-backend/commit/0f4f53a56ad01ab0d7d8a3415393b17599f9cb01))
* unit tests ([46b4400](https://github.com/porturl/porturl-backend/commit/46b44003195e5bceda7ab596acd45c4fe7732982))
* workarounds for react admin frontend to work ([999b71d](https://github.com/porturl/porturl-backend/commit/999b71d3ff342120ac5503a48db0191dd32f5ca7))

## [0.11.0](https://github.com/porturl/porturl-backend/compare/v0.10.0...v0.11.0) (2026-02-28)


### Features

* add flag to fully disable (default) otel logs/traces/metrics collection ([01bdc7c](https://github.com/porturl/porturl-backend/commit/01bdc7cb9eeb249f951b87ff07a32e3c39eb5ff1))
* add full docker compose for local development (untested) ([bcea8d8](https://github.com/porturl/porturl-backend/commit/bcea8d8676927e0c36f678ae1753a379d36fe93f))
* add small script to add adb portforwarding ([3faca65](https://github.com/porturl/porturl-backend/commit/3faca65cb2d1632813ea7da281e58c1e24357c19))
* Add support for linking external Keycloak Clients and Cross-Realm roles ([0edbd3c](https://github.com/porturl/porturl-backend/commit/0edbd3c53366a9ee4f9d7d4f13f613066a559d75))
* add support for opentelemetry tracing (untested) ([6954b64](https://github.com/porturl/porturl-backend/commit/6954b6411e7c6982cb2ef8a9054a02d3492f708f))
* add yaml backend which can be used for infrastruture as code (kubernetes configmap/puppet/...), editing within the app save the changes back to yaml but the admin has to make sure those changes are persisted otherwise they will be overwritten by puppet/argocd/... ([d975a0b](https://github.com/porturl/porturl-backend/commit/d975a0bf23a0a59df84d5a575a9ebf31924d6fb0))
* allow listing realms and filter everything internal from keycloak/porturl ([9a5ea6f](https://github.com/porturl/porturl-backend/commit/9a5ea6fd43a647b879fbddc7da7b6cf35e39476d))
* import/export of apps and categories ([db49bac](https://github.com/porturl/porturl-backend/commit/db49bacb790e9ce0e6b84b76feace83d69e6b4e3))
* listview and alphabetical sorting as setting ([661ed6a](https://github.com/porturl/porturl-backend/commit/661ed6a64874fc59e2a0e0e1699a21136731e8d0))
* manage roles in clients, add cross realm/client management, use dedicated client in master realm for cross realm management, update deps ([9979b05](https://github.com/porturl/porturl-backend/commit/9979b05957efc018907a5d3b613f63b9f9e5c372))
* use isolated chrome session with sso bridge ([745b70a](https://github.com/porturl/porturl-backend/commit/745b70ab49f64b03d3ab1651ee2b6de8437a5ba4))


### Bug Fixes

* broken images due to traefik proxy https rewrite ([2d4e8ad](https://github.com/porturl/porturl-backend/commit/2d4e8addefcd6b463bf22f4e53440b78eb68bf26))
* default sortorder alphabetical ([9440706](https://github.com/porturl/porturl-backend/commit/94407064744537ad2f47e3d66e8d88d0282a030b))
* disabling telemetry actually works now ([a1d75a3](https://github.com/porturl/porturl-backend/commit/a1d75a3b08dae4e8dd3b09d84a466833d40a3a28))
* first login not showing apps/categories due to race condition in user creation logic ([982d351](https://github.com/porturl/porturl-backend/commit/982d351da01da4f5a30c92dc0c43fc6c75afc9a4))
* improve otel timeout strategy to only poll every 30seconds if endpoint is up ([1a850e2](https://github.com/porturl/porturl-backend/commit/1a850e20ad1f145e97cd894fa0c7858f01e1780c))
* opentelemetry collection of logs, metrics and traces now actually works ([752d397](https://github.com/porturl/porturl-backend/commit/752d3972eb02137fea5d5bbf25edd723fa240ad1))
* remove unused category enable/icon fields ([682ce61](https://github.com/porturl/porturl-backend/commit/682ce612460cc78d729bba58f9419ea84062d6da))
* repair broken profile image upload ([3c8a3aa](https://github.com/porturl/porturl-backend/commit/3c8a3aacc3e9b7346951153510eba29485395eae))
* simplify icons (only one size) and fix setting on app creation ([f934ac5](https://github.com/porturl/porturl-backend/commit/f934ac58ab97f02b9df5b5b48e60b0034df59e87))
* startup works now without telemetry configured ([bca8172](https://github.com/porturl/porturl-backend/commit/bca81729e9832860ac41bd04160a6741f6ff3d5d))
* tests ([95fb1f2](https://github.com/porturl/porturl-backend/commit/95fb1f21256e009bbe997204c28db3e62aeb4b9b))
* update testdata script for removed category enable/icon fields, simplified icons for applications ([bc4d5f1](https://github.com/porturl/porturl-backend/commit/bc4d5f19e242e6d7d173c0e43a8c935acd07cb88))
* use debug loglevel instead of info for imagecleanup ([170216d](https://github.com/porturl/porturl-backend/commit/170216d0c156967d56b9ab2b8c4695258ad41b14))
* workaround for github.com/googleapis/release-please/issues/1650 ([7a47d65](https://github.com/porturl/porturl-backend/commit/7a47d65a066cf822b1601fed05e9887e39890fa7))


### Documentation

* update keycloak setup docs and sample realms ([7b66ed5](https://github.com/porturl/porturl-backend/commit/7b66ed59c908bb6323d14832ef2fac870e4a4e68))

## [0.10.0](https://github.com/porturl/porturl-backend/compare/v0.9.2...v0.10.0) (2026-01-18)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* add missing permissions ([bac7576](https://github.com/porturl/porturl-backend/commit/bac7576646f782adc76e7b63e060a0ba06be1b12))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* do the tagging immediately to prevent wrong release-please pr changelogs ([e6db721](https://github.com/porturl/porturl-backend/commit/e6db721c6c915e0604a3532c185290e7e220521b))
* do the tagging immediately to prevent wrong release-please pr changelogs ([d46b079](https://github.com/porturl/porturl-backend/commit/d46b0797bf752f797119f85c3f07e4f8bbeb3113))
* docker step fails due to missing tag ([2bc02a4](https://github.com/porturl/porturl-backend/commit/2bc02a4729703f8e2249920a844f2b85a4aa613b))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* label must exist first ([81edffd](https://github.com/porturl/porturl-backend/commit/81edffd4097d627e3f99df5d5c3f9993df38dd98))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* readd missing github release information ([03def02](https://github.com/porturl/porturl-backend/commit/03def0248644cef1fc51c7c84f7eb2224488e665))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use separate step for finishing release ([b8e721c](https://github.com/porturl/porturl-backend/commit/b8e721ca42f3d63cb64fc3424c8b5f879f6356f1))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))
* wrong indentation ([48e93b7](https://github.com/porturl/porturl-backend/commit/48e93b7435cac20dd9ebe8b0a6680ed0b1ad42f5))

## [0.9.2](https://github.com/porturl/porturl-backend/compare/v0.9.1...v0.9.2) (2026-01-18)


### Bug Fixes

* do the tagging immediately to prevent wrong release-please pr changelogs ([d46b079](https://github.com/porturl/porturl-backend/commit/d46b0797bf752f797119f85c3f07e4f8bbeb3113))

## [0.9.1](https://github.com/porturl/porturl-backend/compare/v0.9.0...v0.9.1) (2026-01-18)


### Bug Fixes

* add missing permissions ([bac7576](https://github.com/porturl/porturl-backend/commit/bac7576646f782adc76e7b63e060a0ba06be1b12))
* readd missing github release information ([03def02](https://github.com/porturl/porturl-backend/commit/03def0248644cef1fc51c7c84f7eb2224488e665))

## [0.9.0](https://github.com/porturl/porturl-backend/compare/v0.8.0...v0.9.0) (2026-01-18)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* docker step fails due to missing tag ([2bc02a4](https://github.com/porturl/porturl-backend/commit/2bc02a4729703f8e2249920a844f2b85a4aa613b))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* label must exist first ([81edffd](https://github.com/porturl/porturl-backend/commit/81edffd4097d627e3f99df5d5c3f9993df38dd98))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use separate step for finishing release ([b8e721c](https://github.com/porturl/porturl-backend/commit/b8e721ca42f3d63cb64fc3424c8b5f879f6356f1))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))
* wrong indentation ([48e93b7](https://github.com/porturl/porturl-backend/commit/48e93b7435cac20dd9ebe8b0a6680ed0b1ad42f5))

## [0.8.0](https://github.com/porturl/porturl-backend/compare/v0.7.1...v0.8.0) (2026-01-18)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* label must exist first ([81edffd](https://github.com/porturl/porturl-backend/commit/81edffd4097d627e3f99df5d5c3f9993df38dd98))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use separate step for finishing release ([b8e721c](https://github.com/porturl/porturl-backend/commit/b8e721ca42f3d63cb64fc3424c8b5f879f6356f1))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))
* wrong indentation ([48e93b7](https://github.com/porturl/porturl-backend/commit/48e93b7435cac20dd9ebe8b0a6680ed0b1ad42f5))

## [0.7.1](https://github.com/porturl/porturl-backend/compare/v0.7.0...v0.7.1) (2026-01-18)


### Bug Fixes

* use separate step for finishing release ([b8e721c](https://github.com/porturl/porturl-backend/commit/b8e721ca42f3d63cb64fc3424c8b5f879f6356f1))

## [0.7.0](https://github.com/porturl/porturl-backend/compare/v0.6.0...v0.7.0) (2026-01-18)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* label must exist first ([81edffd](https://github.com/porturl/porturl-backend/commit/81edffd4097d627e3f99df5d5c3f9993df38dd98))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))

## [0.6.0](https://github.com/porturl/porturl-backend/compare/v0.5.0...v0.6.0) (2026-01-18)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))

## [0.5.0](https://github.com/porturl/porturl-backend/compare/v0.4.0...v0.5.0) (2026-01-18)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* move x-release-please-version to line above to prevent problems on wrong interpretation ([a478267](https://github.com/porturl/porturl-backend/commit/a478267e5ed6f40f631566143e8f9f4c4386bf05))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* use start and end markers for release please version ([49ee08a](https://github.com/porturl/porturl-backend/commit/49ee08a3b5a96848918fbc5abc346eb89e40f208))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))

## [0.4.0](https://github.com/porturl/porturl-backend/compare/v0.3.0...v0.4.0) (2026-01-17)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([19e5c2a](https://github.com/porturl/porturl-backend/commit/19e5c2a4900a543e45bf052e67c6a27e1733fc03))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))

## [0.3.0](https://github.com/porturl/porturl-backend/compare/v0.2.2...v0.3.0) (2026-01-17)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))
* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))
* wrong flag for finding release pr ([92cd0a4](https://github.com/porturl/porturl-backend/commit/92cd0a4dd0af9499b7e2b0afd0cc84a3891e5600))

## [0.2.2](https://github.com/porturl/porturl-backend/compare/v0.2.1...v0.2.2) (2026-01-17)


### Bug Fixes

* use draft release until artifacts have been published, use personal access token ([fc35520](https://github.com/porturl/porturl-backend/commit/fc35520224d98109bd5312a13c5e0e85cae52bc9))

## [0.2.1](https://github.com/porturl/porturl-backend/compare/v0.2.0...v0.2.1) (2026-01-17)


### Bug Fixes

* very important docs fix ([2f3e5f9](https://github.com/porturl/porturl-backend/commit/2f3e5f9d6161a5c296b1ce3154aa5cc4ef376a63))

## [0.2.0](https://github.com/porturl/porturl-backend/compare/v0.1.0...v0.2.0) (2026-01-17)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))

## [0.1.0](https://github.com/porturl/porturl-backend/compare/porturl-backend-v0.0.9...porturl-backend-v0.1.0) (2026-01-17)


### Features

* add conflict in case of adding already existing category, add endpoint for batch reordering ([b7626ae](https://github.com/porturl/porturl-backend/commit/b7626aeeb0f3a6bb90eec0a60e5ca2bdd7822b67))
* add cors debug logger, fix cors config for web frontend ([c8d393e](https://github.com/porturl/porturl-backend/commit/c8d393e02e1823ada150a79b17ba5b4deacd9cc0))
* add issuer-uri to actuator/info endpoint for consumption by the android app ([f9b6023](https://github.com/porturl/porturl-backend/commit/f9b60230e8464d7a59a602d033d8ca5c98114bd3))
* add JVM docker image build and release ([2a441d5](https://github.com/porturl/porturl-backend/commit/2a441d5b9a55989bd90ef54820e6d5b8f20c45ba))
* add keycloak roles (untested, WIP) ([e5b2867](https://github.com/porturl/porturl-backend/commit/e5b28672400c867cb0b3c9e2069486cb91ad13d6))
* add sortorder per category, add category support ([5a6819c](https://github.com/porturl/porturl-backend/commit/5a6819c268ef4ff52eaf0008122761f35624c1fb))
* add swagger-ui ([200cf1b](https://github.com/porturl/porturl-backend/commit/200cf1b5c35a83aca6cf23823808c62970b55c5c))
* add user profile image support ([c97b6d6](https://github.com/porturl/porturl-backend/commit/c97b6d653f79047b52abcc8cd54b098df3a98eeb))
* allow adding/removing roles from applications ([bfa3a1d](https://github.com/porturl/porturl-backend/commit/bfa3a1d34ef4dc108a888281949ab744e5f8ab9c))
* build static binary instead of dynamically linked ([cdeddbe](https://github.com/porturl/porturl-backend/commit/cdeddbed0b223d4886de8e4dd67d60db657aaa1f))
* swagger auth support, add additional endpoints for roles, add flyway migration for users ([33d9e2c](https://github.com/porturl/porturl-backend/commit/33d9e2c40449408de19529447a29ac08fde55299))
* switch to flyway for db schema, add category and images support, enhance test data generation ([20604ff](https://github.com/porturl/porturl-backend/commit/20604ffad913ebf8647da6d265ea1cb0a2e078be))
* uploaded image cleanup job (disabled by default) ([787abcf](https://github.com/porturl/porturl-backend/commit/787abcf10706d6995e5e3718b204f47e0bdb3fd5))


### Bug Fixes

* add content-type to image endpoint ([dd36489](https://github.com/porturl/porturl-backend/commit/dd36489fef7f24a11851e7739e928ddf487c18c9))
* add missing dependency (ld: cannot find -lz) ([7782f11](https://github.com/porturl/porturl-backend/commit/7782f11f7661e8c0885b2d4fb51007ce84dfb249))
* allow all headers to prevent cors errors on adding applications through frontend ([0146f46](https://github.com/porturl/porturl-backend/commit/0146f462fd259f5e0259c42d5441c5da4050ce86))
* build mostly static executable without musl ([c53e11f](https://github.com/porturl/porturl-backend/commit/c53e11f667ce74c43269d0ff44de33dd3c38aa11))
* build native binary using compatibility arch mode ([9da00d6](https://github.com/porturl/porturl-backend/commit/9da00d6d3e008f7ee407d617950a5fcbd74574cd))
* don't cleanup user images ([cdf355d](https://github.com/porturl/porturl-backend/commit/cdf355d13c89bad669e47db4281c9e88f1c0a76a))
* flyway migrations not being applied ([8dee94e](https://github.com/porturl/porturl-backend/commit/8dee94efc81b8314923ad8a29c5fba27095bc4c0))
* image upload/retrieval works now ([5d8937c](https://github.com/porturl/porturl-backend/commit/5d8937c3bd33a24bf083f3267b3ee34b3aa859c7))
* missing endpoint for reordering, fix unit test ([e9a1dba](https://github.com/porturl/porturl-backend/commit/e9a1dba10f1c25f38445fc1e5e533ccad5df615c))
* read cors settings from application.yaml ([16de912](https://github.com/porturl/porturl-backend/commit/16de912a726c42ff28e99a1d2a1d865ff781f4a2))
* readd missing endpoint ([3ea72dc](https://github.com/porturl/porturl-backend/commit/3ea72dcf2253cbb6d997ddcfa1a3f118a92c3e7d))
* remove data-rest as it exposes the entities via rest api directly ([c22776a](https://github.com/porturl/porturl-backend/commit/c22776a9d60eeb110592692cf9c28123108dcd85))
* remove permitAll as this matches first before cors configuration ([1f5760a](https://github.com/porturl/porturl-backend/commit/1f5760af4e65ede2337f7778e7d1b852d2ca55c1))
* revert missing code ([cba55c8](https://github.com/porturl/porturl-backend/commit/cba55c8597970c7874cc1726f4183aae9cfa47ae))
