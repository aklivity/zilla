#!/bin/bash
#
# Copyright 2021-2026 Aklivity Inc
#
# Licensed under the Aklivity Community License (the "License"); you may not use
# this file except in compliance with the License.  You may obtain a copy of the
# License at
#
#   https://www.aklivity.io/aklivity-community-license/
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
# WARRANTIES OF ANY KIND, either express or implied.  See the License for the
# specific language governing permissions and limitations under the License.
#

# server/keys    PKCS12  localhost certificate signed by the private server CA
# server/trust   PKCS12  private client CA, to verify client certificates
# client/trust   PKCS12  private server CA, replaces the JVM default trust
# client/keys    PKCS12  client certificate signed by the private client CA
# client/trust.jks, client/keys.jks   the same material as JKS, a non-default store type

set -e

PASS=generated
VALIDITY=3650
DNAME="C=US, ST=California, O=Aklivity, OU=Development"
WORK=$(mktemp -d)
trap 'rm -rf "${WORK}"' EXIT

rm -rf server client
mkdir -p server client

make_ca()
{
  keytool -genkeypair -keystore ${WORK}/$1.p12 -storetype PKCS12 -storepass ${PASS} -keypass ${PASS} -alias $1 \
    -dname "${DNAME}, CN=$1" -validity ${VALIDITY} -keyalg RSA -ext bc:c
  keytool -exportcert -keystore ${WORK}/$1.p12 -storepass ${PASS} -alias $1 -rfc > ${WORK}/$1.crt
}

make_leaf()
{
  # $1 = ca, $2 = alias, $3 = output keystore, $4 = extra gencert options
  keytool -genkeypair -keystore $3 -storetype PKCS12 -storepass ${PASS} -keypass ${PASS} -alias $2 \
    -dname "${DNAME}, CN=$2" -validity ${VALIDITY} -keyalg RSA
  keytool -certreq -keystore $3 -storepass ${PASS} -alias $2 -rfc > ${WORK}/$2.csr
  keytool -gencert -keystore ${WORK}/$1.p12 -storepass ${PASS} -alias $1 -rfc -validity ${VALIDITY} $4 \
    < ${WORK}/$2.csr > ${WORK}/$2.crt
  keytool -importcert -keystore $3 -storepass ${PASS} -alias $1 -noprompt < ${WORK}/$1.crt
  keytool -importcert -keystore $3 -storepass ${PASS} -alias $2 < ${WORK}/$2.crt
  keytool -delete -keystore $3 -storepass ${PASS} -alias $1
}

make_trust()
{
  keytool -importcert -keystore $1 -storetype $3 -storepass ${PASS} -alias $2 -noprompt < ${WORK}/$2.crt
}

make_ca serverca
make_ca clientca

make_leaf serverca localhost server/keys "-ext ku:c=dig,keyenc -ext SAN=dns:localhost,ip:127.0.0.1"
make_leaf clientca client1 client/keys "-ext ku:c=dig,keyenc"

make_trust server/trust clientca PKCS12
make_trust client/trust serverca PKCS12
make_trust client/trust.jks serverca JKS

keytool -importkeystore -srckeystore client/keys -srcstorepass ${PASS} -destkeystore client/keys.jks -deststoretype JKS \
  -deststorepass ${PASS} -noprompt
