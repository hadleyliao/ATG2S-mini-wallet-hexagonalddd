/**
 * 輸入埠（Inbound Port / Driving Port）：用例介面與其契約資料。
 * <p>Create / Debit / Credit / Freeze / Get 五個用例介面，由 application.service 實作、由 web.controller 呼叫。
 * <p>Command 與 WalletResult 也放在本套件：它們是「埠的契約」的一部分。
 * 若把它們放到 application，domain 就會反向依賴 application，違反六角架構最核心的依賴規則
 * （依賴只能由外向內）。
 */
package com.example.mini_wallet_hexagonalddd.domain.port.in;
