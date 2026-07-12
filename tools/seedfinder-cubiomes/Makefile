CUBIOMES_DIR ?= ../../third_party/cubiomes
BUILD_DIR ?= build
TARGET ?= $(BUILD_DIR)/seedfinder
CC ?= cc
CFLAGS ?= -O3 -Wall -Wextra -fwrapv
LDFLAGS ?= -lm -pthread

.PHONY: all clean

all: $(TARGET)

$(CUBIOMES_DIR)/libcubiomes.a:
	$(MAKE) -C $(CUBIOMES_DIR) release

$(TARGET): seedfinder.c $(CUBIOMES_DIR)/libcubiomes.a
	mkdir -p $(BUILD_DIR)
	$(CC) $(CFLAGS) -I$(CUBIOMES_DIR) seedfinder.c $(CUBIOMES_DIR)/libcubiomes.a $(LDFLAGS) -o $(TARGET)

clean:
	$(RM) -r $(BUILD_DIR)
