# 3x-ui-wrapper

[![JitPack](https://jitpack.io/v/megoRU/3x-ui-wrapper.svg)](https://jitpack.io/#megoRU/3x-ui-wrapper)

Java API-обёртка для панели [3x-ui](https://github.com/MHSanaei/3x-ui), разработанная [@megoRU](https://github.com/megoRU).
Позволяет полноценно взаимодействовать с панелью 3x-ui через HTTP API.

---

## 📦 Установка (Maven)

Добавьте репозиторий JitPack и зависимость:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.megoRU</groupId>
    <artifactId>3x-ui-wrapper</artifactId>
    <version>2.5.4</version>
</dependency>
```

---

## 🚀 Примеры использования

### ➖ Удаление конфигурации клиента

```java
ThreeUIAPI threeUIAPI = new ThreeUIAPI.Builder()
        .setHost("https://your-host:port")
        .setToken("TestTokenPhQgU9Cr84AqJ9f0hyPE")
        .enableDevMode()
        .build();

boolean deleted = threeUIAPI.deleteClient("email");

System.out.println("Клиент удалён: " + deleted);
```

### ➕ Создание конфигурации клиента

```java
ThreeUIAPI threeUIAPI = new ThreeUIAPI.Builder()
        .setHost("https://your-host:port")
        .setToken("TestTokenPhQgU9Cr84AqJ9f0hyPE")
        .enableDevMode()
        .build();

ClientBuilder clientBuilder = new ClientBuilder();
clientBuilder.setEmail("TestEmail");
clientBuilder.setId(UUID.randomUUID().toString());
clientBuilder.setLimitIp(3);
clientBuilder.setFlow(FlowEnum.XLTS_RPRX_VISION);
clientBuilder.setEnable(true);

Client client = new Client();
client.setClient(clientBuilder);
client.setInboundId(1);

boolean created = threeUIAPI.addClient(client);

System.out.println("Клиент создан: " + created);
```

---

## 📄 Лицензия

Данная библиотека распространяется по лицензии MIT.
## Изменения 2.5.0

- `updateClient` сохраняет текущие поля клиента и применяет только заданные значения.
  Числовые поля и `enable` в `ClientSettings` теперь nullable: `null` означает не менять,
  явный `0`/`false` означает установить значение. Обновление выполняет GET, затем POST;
  конкурентные изменения одного клиента необходимо сериализовать на стороне приложения.
- `tgId` использует 64-битный тип: `Long` в обновлении и `long` при создании.
  После обновления зависимости пересоберите приложение (изменились сигнатуры модели).
- `setClientEnable(email, enable)` переключает только состояние клиента, не меняя лимиты,
  срок и реквизиты. `setClientsEnable(emails, enable)` возвращает `changed` и `skipped`;
  проверяйте `skipped`, даже если API вернул `success: true`.
- `deleteClient(email, true)` сохраняет статистику; обычный `deleteClient(email)` удаляет её.
  Удаление затрагивает все привязанные inbound. Для одного inbound используйте `detachClient`.
- Бэкапы проверяются по сигнатуре SQLite/PostgreSQL и сохраняются в уникальные временные
  файлы `.db`/`.dump`. Вызывающий код должен переместить или удалить возвращённый файл.
  JSON с ошибкой и HTML больше не сохраняются как успешные бэкапы.
- Ошибка обновления/удаления не гарантирует отсутствие изменений: часть inbound могла
  обработать запрос. Перед повтором проверяйте фактическое состояние панели.

```java
threeUIAPI.setClientEnable("email", false);
threeUIAPI.setClientEnable("email", true);
threeUIAPI.deleteClient("email", true); // сохранить статистику
```

## Изменения 2.5.1

- Исправлено ложное исключение при успешном включении/выключении клиента:
  отсутствующее поле skipped или null теперь возвращается как пустой список.
  Реальные пропуски и ошибки API по-прежнему обрабатываются как ошибки.

## Изменения 2.5.3

- Реализован `getClients()` как алиас `getClientsList()`: GET `/panel/api/clients/list`,
  результат `List<ClientTraffics>` с вложенной статистикой `traffic` и `inboundIds`.
- Реализован `resetAllTraffics()` как алиас `resetAllInboundsTraffics()`:
  POST `/panel/api/inbounds/resetAllTraffics`, сбрасывает только трафик inbound. Ошибка выбора endpoint исправлена в 2.5.4.
- Оба метода проверяют ошибки HTTP и `success: false` стандартными исключениями враппера.
## Изменения 2.5.4

- Исправлен `resetAllTraffics()`: теперь вызывает POST `/panel/api/clients/resetAllTraffics`
  и сбрасывает счётчики up/down всех клиентов. Квоты и сроки действия сохраняются.
- `resetAllInboundsTraffics()` по-прежнему вызывает POST `/panel/api/inbounds/resetAllTraffics`
  и сбрасывает только счётчики inbound, не клиентские. В 2.5.3 эти операции ошибочно считались одной.
- Согласно API панели, сброс клиентских счётчиков вызывает перезапуск Xray, если счётчики изменились.