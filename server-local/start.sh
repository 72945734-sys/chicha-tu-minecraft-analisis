#!/usr/bin/env bash
exec /usr/lib/jvm/java-25-openjdk/bin/java -Xms2G -Xmx4G -XX:+UseZGC -jar paper-26.3.jar --nogui
