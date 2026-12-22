/**
 * 領域核心層（Domain）。
 * <p>純業務邏輯與不變量（Invariants）所在之處，<b>零框架依賴</b>：
 * 禁止 import Spring、JPA、Jackson、Lombok 與任何資料庫驅動。
 * <p>依賴方向：本層不依賴任何其他層；application、infrastructure、web 皆依賴本層。
 */
package com.example.mini_wallet_hexagonalddd.domain;
