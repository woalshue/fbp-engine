package com.fbp.engine.practice.modbus;

public class ModbusTcpFrame {
    /*
    과제 3-1: MODBUS TCP 프레임을 수작업으로 조립하고 해석하는 연습을 하라.

    아래 시나리오의 요청/응답 프레임을 바이트 배열로 작성한다 (종이 또는 코드).
        슬레이브 1, 주소 10번부터 Holding Register 5개 읽기 (FC 03)
        슬레이브 1, 주소 5번에 값 1234 쓰기 (FC 06)
        읽기 응답: 레지스터 5개 값이 [100, 200, 300, 400, 500]
    각 바이트의 의미를 주석으로 표기하라.
     */

    /*
    - 시나리오 1 : FC 03 (Holding Register 읽기 요청)
      슬레이브 1, 주소 10번(0x0A)부터 5개(0x05)의 Holding Register 읽기 (FC 03)
      Transaction ID : 임의로 1(00 01) 부여
      전체 길이 : Unit ID(1) + PDU(5) = 총 6바이트 (00 06)

        [요청 프레임: 총 12 Byte]
        00 01  // [MBAP] Transaction ID : 1 (응답 시 그대로 돌아와야 함)
        00 00  // [MBAP] Protocol ID    : 0 (항상 0 = MODBUS)
        00 06  // [MBAP] Length         : 6 (이후로 6바이트가 남았다는 뜻)
        01     // [MBAP] Unit ID        : 1 (슬레이브 1번)
        03     // [PDU]  Function Code  : 3 (Read Holding Registers)
        00 0A  // [PDU]  Start Address  : 10 (10진수 10 = 16진수 0A)
        00 05  // [PDU]  Quantity       : 5 (5개의 레지스터를 읽겠다)
     */

    /*
    - 시나리오 2 : FC 06 (Single Register 쓰기 요청)
      슬레이브 1, 주소 5번(0x05)에 값 1234(0x04D2) 쓰기
      Transaction ID : 이전과 구분하기 위해 2(00 02) 부여
      전체 길이 : Unit ID(1) + PDU(5) = 총 6바이트(00 06)
      값 변환 : 10진수 1234 = 16진수 04D2

        [요청 프레임: 총 12 Byte]
        00 02  // [MBAP] Transaction ID : 2
        00 00  // [MBAP] Protocol ID    : 0
        00 06  // [MBAP] Length         : 6
        01     // [MBAP] Unit ID        : 1 (슬레이브 1번)
        06     // [PDU]  Function Code  : 6 (Write Single Register)
        00 05  // [PDU]  Register Addr  : 5 (10진수 5 = 16진수 05)
        04 D2  // [PDU]  Value          : 1234 (10진수 1234 = 16진수 04D2)
     */

    /*
    - 시나리오 3: FC 03 (읽기 응답)
      읽기 응답: 시나리오 1의 응답. 레지스터 5개 값이 [100, 200, 300, 400, 500]
      Transaction ID: 시나리오 1의 요청과 반드시 같아야 함 (00 01)
      데이터 크기 변환:
        100 = 00 64
        200 = 00 C8
        300 = 01 2C
        400 = 01 90
        500 = 01 F4
      Byte Count: 5개 레지스터 × 2바이트 = 10바이트 (0A)
      전체 길이: Unit ID(1) + FC(1) + ByteCount(1) + Data(10) = 총 13바이트 (00 0D)

        [응답 프레임: 총 19 Byte]
        00 01  // [MBAP] Transaction ID : 1 (요청 1에 대한 응답임을 증명)
        00 00  // [MBAP] Protocol ID    : 0
        00 0D  // [MBAP] Length         : 13 (이후로 13바이트가 남았다는 뜻, 16진수 0D)
        01     // [MBAP] Unit ID        : 1
        03     // [PDU]  Function Code  : 3 (요청했던 FC 그대로 에코)
        0A     // [PDU]  Byte Count     : 10 (실제 데이터의 바이트 수, 5개 레지스터 * 2)
        00 64  // [PDU]  Data (Reg 10)  : 100
        00 C8  // [PDU]  Data (Reg 11)  : 200
        01 2C  // [PDU]  Data (Reg 12)  : 300
        01 90  // [PDU]  Data (Reg 13)  : 400
        01 F4  // [PDU]  Data (Reg 14)  : 500
     */
}
