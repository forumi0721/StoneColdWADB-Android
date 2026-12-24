# StoneCold WADB

루팅된 Android 기기에서 TCP 포트 5555를 통해 ADB를 켜고 끄는 앱입니다. 활성화 알림을 누르면 비활성화를 시도합니다.

- Android 11 이상, 루트 권한 및 기기에서 `su`, `setprop`, `stop`, `start` 지원 필요
- Android 13 이상에서는 알림 권한을 허용해야 알림이 표시됩니다.
- 활성화는 `setprop service.adb.tcp.port 5555`, 비활성화는 `setprop service.adb.tcp.port -1` 후 adbd를 재시작합니다. ROM이나 ADB 설정에 따라 동작하지 않을 수 있습니다.
- 표시되는 상태는 로컬 TCP 5555 연결 가능 여부입니다. 다른 프로세스가 해당 포트를 사용하면 ADB 상태와 다를 수 있으며, 앱을 열거나 새로고침할 때 갱신됩니다. Android 설정의 페어링 기반 무선 디버깅은 제어하지 않습니다.
- 화면에서 현재 Wi-Fi IPv4 주소와 연결 명령을 확인하고 복사할 수 있습니다. Wi-Fi 연결 상태 및 주소 변경 시 자동으로 갱신됩니다. 네트워크 상태 확인에 `ACCESS_NETWORK_STATE`를 사용합니다.
- 신뢰할 수 있는 네트워크에서 사용하고 사용 후 끄세요. 연결: `adb connect <기기 IP>:5555`.

빌드: `./gradlew assembleDebug testDebugUnitTest lintDebug`. 템플릿의 업데이트 기능과 릴리스 구성을 유지합니다. ViewModel Compose 의존성은 화면 상태 관리에 사용합니다.

## 빌드 도구 경고

공통 템플릿의 AGP 9.5.2, Gradle 9.9.2, Kotlin 2.2.10 및 AndroidX 버전을 유지하므로 lint가 더 최신 버전을 안내할 수 있습니다. AGP 내장 Kotlin 플러그인은 Gradle의 `Configuration.setVisible` 사용 중단 경고도 출력합니다. 공통 도구 버전 변경은 상위 `docs/gradle-maintenance.md`의 호환성 검증을 거쳐 템플릿과 함께 진행합니다.
